package com.los.loanApplication;

import com.los.documentStorage.DocumentReadabilityValidator;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.util.Locale;

final class LoanUploadValidator {
    static final long MAX_BYTES=10L*1024*1024;
    static final long MAX_COMBINED_BYTES=50L*1024*1024;
    record Validated(String name,String extension,String contentType,byte[] content) {}
    static Validated validate(MultipartFile file) {
        if(file==null || file.isEmpty() || file.getSize()>MAX_BYTES)throw new IllegalArgumentException("Each document must be non-empty and at most 10 MB");
        String name=file.getOriginalFilename();
        if(name==null)throw new IllegalArgumentException("Document filename is required");
        name=name.replace('\\','/'); name=name.substring(name.lastIndexOf('/')+1).replaceAll("[\\p{Cntrl}]", "_");
        if(name.isBlank() || name.length()>255)throw new IllegalArgumentException("Invalid document filename");
        String extension=name.substring(name.lastIndexOf('.')+1).toUpperCase(Locale.ROOT);
        byte[] content;
        try {content=file.getBytes();}catch(IOException ex){throw new IllegalArgumentException("Document could not be read");}
        String type=null;
        if(extension.equals("PDF") && starts(content,0x25,0x50,0x44,0x46,0x2d))type="application/pdf";
        if(extension.equals("PNG") && starts(content,0x89,0x50,0x4e,0x47,0x0d,0x0a,0x1a,0x0a))type="image/png";
        if((extension.equals("JPG") || extension.equals("JPEG")) && starts(content,0xff,0xd8,0xff))type="image/jpeg";
        if(extension.equals("WEBP") && content.length>=12 && starts(content,0x52,0x49,0x46,0x46) && content[8]=='W' && content[9]=='E' && content[10]=='B' && content[11]=='P')type="image/webp";
        if(type==null)throw new IllegalArgumentException("Document content must match PDF, JPG, JPEG, PNG or WEBP format");
        DocumentReadabilityValidator.validate(content,type);
        return new Validated(name,extension,type,content);
    }
    private static boolean starts(byte[] bytes,int... signature) {
        if(bytes.length<signature.length)return false;
        for(int i=0;i<signature.length;i++)if((bytes[i]&255)!=signature[i])return false;
        return true;
    }
}

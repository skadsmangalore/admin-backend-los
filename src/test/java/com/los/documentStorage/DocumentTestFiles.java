package com.los.documentStorage;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;

public final class DocumentTestFiles {
    private DocumentTestFiles() {}
    public static byte[] pdf() {
        try (var document = new PDDocument(); var bytes = new ByteArrayOutputStream()) {
            document.addPage(new PDPage());
            document.save(bytes);
            return bytes.toByteArray();
        } catch (Exception ex) { throw new IllegalStateException(ex); }
    }
    public static byte[] largePdf(int size) {
        byte[] original = pdf();
        String text = new String(original, StandardCharsets.ISO_8859_1);
        int start = text.lastIndexOf("startxref");
        if (start < 0 || size < original.length) throw new IllegalStateException("Invalid test PDF");
        byte[] large = Arrays.copyOf(original, size);
        Arrays.fill(large, original.length, size, (byte) ' ');
        System.arraycopy(original, start, large, size - (original.length - start), original.length - start);
        return large;
    }
    public static byte[] image(String format) {
        try (var bytes = new ByteArrayOutputStream()) {
            if (!ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), format, bytes)) throw new IllegalStateException("Missing image writer");
            return bytes.toByteArray();
        } catch (Exception ex) { throw new IllegalStateException(ex); }
    }
    public static byte[] webp() {
        return Base64.getDecoder().decode("UklGRiIAAABXRUJQVlA4IBYAAAAwAQCdASoBAAEAAUAmJaQAA3AA/v89WAAAAA==");
    }
}

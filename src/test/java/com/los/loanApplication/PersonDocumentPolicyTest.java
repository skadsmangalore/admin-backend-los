package com.los.loanApplication;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class PersonDocumentPolicyTest {
    private final ObjectMapper mapper=new ObjectMapper();

    @Test void requiresEachApplicablePersonToHaveTheirOwnDocument() throws Exception {
        var policy=mapper.readTree("""
          {"mandatory":true,"applicantRoles":["Primary Applicant","Co-applicant"],"minimumDocuments":1,"maximumDocuments":2}
          """);
        var people=List.of(new PersonDocumentPolicy.Person("primary","Primary Applicant"),new PersonDocumentPolicy.Person("co-1","Co-applicant"));
        var onlyPrimary=List.of(new PersonDocumentPolicy.Attachment("primary"));
        assertThrows(IllegalArgumentException.class,()->PersonDocumentPolicy.validate("PAN",policy,people,onlyPrimary,true));
        assertDoesNotThrow(()->PersonDocumentPolicy.validate("PAN",policy,people,List.of(new PersonDocumentPolicy.Attachment("primary"),new PersonDocumentPolicy.Attachment("co-1")),true));
    }

    @Test void rejectsMoreThanMaximumForTheSamePerson() throws Exception {
        var policy=mapper.readTree("""
          {"mandatory":true,"applicantRoles":["Guarantor"],"minimumDocuments":1,"maximumDocuments":1}
          """);
        var people=List.of(new PersonDocumentPolicy.Person("g1","Guarantor"));
        assertThrows(IllegalArgumentException.class,()->PersonDocumentPolicy.validate("PAN",policy,people,List.of(new PersonDocumentPolicy.Attachment("g1"),new PersonDocumentPolicy.Attachment("g1")),false));
    }
    @Test void optionalDocumentsAreNotRequiredButMustMeetTheMinimumWhenProvided() throws Exception {
        var policy=mapper.readTree("""
          {"mandatory":false,"applicantRoles":["Primary Applicant"],"minimumDocuments":2,"maximumDocuments":3}
          """);
        var people=List.of(new PersonDocumentPolicy.Person("PRIMARY","Primary Applicant"));
        assertDoesNotThrow(()->PersonDocumentPolicy.validate("Statement",policy,people,List.of(),true));
        assertThrows(IllegalArgumentException.class,()->PersonDocumentPolicy.validate("Statement",policy,people,List.of(new PersonDocumentPolicy.Attachment("PRIMARY")),true));
    }
}

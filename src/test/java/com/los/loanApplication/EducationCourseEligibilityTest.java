package com.los.loanApplication;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EducationCourseEligibilityTest {
    private final ObjectMapper mapper=new ObjectMapper();

    @Test void undergraduateRuleChecksStudyLevelWithoutRequiringSubject() {
        var product=mapper.createObjectNode().put("eligibleCourseCategory","UG");
        var fields=mapper.createObjectNode().put("educationStudyLevel","UG").put("educationCourseProgram","Undergraduate");
        assertDoesNotThrow(()->EducationCourseEligibility.validate(product,fields,true));
        fields.put("educationStudyLevel","PG").put("educationCourseProgram","Postgraduate");
        assertThrows(IllegalArgumentException.class,()->EducationCourseEligibility.validate(product,fields,true));
    }

    @Test void subjectRuleChecksTextAndAllowsIncompleteDrafts() {
        var product=mapper.createObjectNode().put("eligibleCourseCategory","Engineering, Medical");
        var fields=mapper.createObjectNode().put("educationStudyLevel","UG").put("educationCourseProgram","Undergraduate");
        assertDoesNotThrow(()->EducationCourseEligibility.validate(product,fields,false));
        assertThrows(IllegalArgumentException.class,()->EducationCourseEligibility.validate(product,fields,true));
        fields.put("educationCourseCategory","medical");
        assertDoesNotThrow(()->EducationCourseEligibility.validate(product,fields,true));
        fields.put("educationCourseCategory","Unrelated Engineering");
        assertThrows(IllegalArgumentException.class,()->EducationCourseEligibility.validate(product,fields,true));
        fields.put("educationCourseCategory",123);
        assertThrows(IllegalArgumentException.class,()->EducationCourseEligibility.validate(product,fields,false));
    }

    @Test void programAndStudyLevelMustMatchConfiguredProductChoices() {
        var product=mapper.createObjectNode().put("eligibleCourseCategory","Engineering").put("studyLevel","PG").put("courseTypeProgram","M.Tech");
        var fields=mapper.createObjectNode().put("educationStudyLevel","PG").put("educationCourseProgram","M.Tech").put("educationCourseCategory","Engineering");
        assertDoesNotThrow(()->EducationCourseEligibility.validate(product,fields,true));
        fields.put("educationCourseProgram","B.Tech");
        assertThrows(IllegalArgumentException.class,()->EducationCourseEligibility.validate(product,fields,true));
        fields.put("educationCourseProgram","M.Tech").put("educationStudyLevel","UG");
        assertThrows(IllegalArgumentException.class,()->EducationCourseEligibility.validate(product,fields,true));
    }
}

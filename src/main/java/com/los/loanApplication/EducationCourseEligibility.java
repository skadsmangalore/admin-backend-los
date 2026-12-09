package com.los.loanApplication;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;

/** Keeps the applicant's field of study separate from their study level. */
final class EducationCourseEligibility {
    private static final Set<String> LEVELS=Set.of("undergraduate","postgraduate","diploma","professional","vocational","other","phd");
    private EducationCourseEligibility() {}

    static void validate(JsonNode product, JsonNode fields, boolean submitting) {
        validateChoice(product,fields,"studyLevel","educationStudyLevel","Study level",submitting);
        validateChoice(product,fields,"courseTypeProgram","educationCourseProgram","Course / program",submitting);
        if(fields.hasNonNull("educationCourseCategory") && !fields.path("educationCourseCategory").isTextual())
            throw new IllegalArgumentException("Course category / subject must be text.");
        String rawSubject=fields.path("educationCourseCategory").asText("").trim();
        if(rawSubject.length()>200) throw new IllegalArgumentException("Course category / subject must be at most 200 characters.");
        String subject=normalize(rawSubject), level=normalize(fields.path("educationStudyLevel").asText(""));
        String course=normalize(fields.path("educationCourseProgram").asText(""));
        var allowed=Arrays.stream(product.path("eligibleCourseCategory").asText("").split(","))
            .map(EducationCourseEligibility::normalize).filter(s->!s.isEmpty()).toList();
        if(allowed.isEmpty()) return;
        boolean match=allowed.stream().anyMatch(item -> {
            if(item.equals("undergraduate") || item.equals("postgraduate")) {
                String selected=level.isEmpty() && LEVELS.contains(course) ? course : level;
                return item.equals(selected) && (!Set.of("undergraduate","postgraduate").contains(course) || course.equals(item));
            }
            return LEVELS.contains(item) ? item.equals(level) || item.equals(course) : !subject.isEmpty() && item.equals(subject);
        });
        if(match) return;
        boolean needsSubject=allowed.stream().anyMatch(item->!LEVELS.contains(item));
        if(needsSubject && subject.isEmpty()) {
            if(submitting) throw new IllegalArgumentException("Course category / subject is required to check this product's eligible subjects.");
        } else if(!subject.isEmpty() && needsSubject) {
            throw new IllegalArgumentException("Course category / subject does not match this product's eligible course categories.");
        } else if(!needsSubject && (submitting || !level.isEmpty() || !course.isEmpty())) {
            throw new IllegalArgumentException("The entered course does not match this product's eligible course categories.");
        }
    }

    private static void validateChoice(JsonNode product, JsonNode fields, String productKey,
                                       String fieldKey, String label, boolean submitting) {
        var allowed=Arrays.stream(product.path(productKey).asText("").split(","))
            .map(String::trim).filter(value->!value.isEmpty()).toList();
        if(allowed.isEmpty()) return;
        if(fields.hasNonNull(fieldKey) && !fields.path(fieldKey).isTextual())
            throw new IllegalArgumentException(label+" must be text.");
        String value=fields.path(fieldKey).asText("").trim();
        if(value.isEmpty()) {
            if(submitting) throw new IllegalArgumentException(label+" is required by this product.");
        } else if(allowed.stream().noneMatch(choice->choice.equalsIgnoreCase(value))) {
            throw new IllegalArgumentException(label+" must match one of the product's configured options.");
        }
    }

    private static String normalize(String input) {
        String value=input.trim().toLowerCase(Locale.ROOT).replaceAll("[\\s-]+","");
        return switch(value) { case "ug", "undergraduate" -> "undergraduate"; case "pg", "postgraduate" -> "postgraduate"; default -> value; };
    }
}

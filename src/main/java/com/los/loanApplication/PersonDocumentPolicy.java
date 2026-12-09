package com.los.loanApplication;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

final class PersonDocumentPolicy {
    record Person(String id,String role) {}
    record Attachment(String personId) {}
    static void validate(String name,JsonNode policy,List<Person> people,List<Attachment> files,boolean submitting) {
        Set<String> roles=new HashSet<>();
        policy.path("applicantRoles").forEach(role->roles.add(role.asText()));
        Set<String> allowed=new HashSet<>();
        for(Person person:people) if(roles.contains(person.role()) && !allowed.add(person.id()))
            throw new IllegalArgumentException("Duplicate person identity for document " + name);
        Map<String,Integer> counts=new HashMap<>();
        for(Attachment file:files) {
            if(!allowed.contains(file.personId())) throw new IllegalArgumentException(name + ": select an applicable person for each document");
            counts.merge(file.personId(),1,Integer::sum);
        }
        int min=Math.max(policy.path("mandatory").asBoolean()?1:0,policy.path("minimumDocuments").asInt(0)),max=policy.path("maximumDocuments").isNull()?1:policy.path("maximumDocuments").asInt(1);
        for(String id:allowed) {
            int count=counts.getOrDefault(id,0);
            if(count>max) throw new IllegalArgumentException(name + ": too many documents for person " + id);
            if(submitting && (policy.path("mandatory").asBoolean() || count>0) && count<min) throw new IllegalArgumentException(name + ": minimum document count not met for person " + id);
        }
    }
}

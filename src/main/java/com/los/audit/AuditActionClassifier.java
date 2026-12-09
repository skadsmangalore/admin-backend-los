package com.los.audit;

import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Set;

/** Classifies supported write endpoints without ever inspecting request bodies or query strings. */
@Component
public class AuditActionClassifier {
    private static final Set<String> WRITE_METHODS = Set.of("POST", "PUT", "PATCH", "DELETE");

    public record Action(String moduleName, String actionName, String recordType, String entityId) {}

    static String outcomeName(String moduleName, String actionName, String status) {
        if ("FAILED".equals(status) && "Loan Application".equals(moduleName)
                && "Loan Application Created".equals(actionName)) {
            return "Loan Application Creation Attempt";
        }
        return actionName;
    }

    public Action classify(String method, String path) {
        if (method == null || path == null || !WRITE_METHODS.contains(method.toUpperCase(Locale.ROOT))) return null;
        String[] segments = path.split("/");
        if (segments.length < 3 || !"api".equals(segments[1])) return null;
        String root = segments[2];
        String verb = segments[segments.length - 1].toLowerCase(Locale.ROOT);
        String operation = switch (method.toUpperCase(Locale.ROOT)) {
            case "POST" -> "Created";
            case "PUT", "PATCH" -> "Updated";
            default -> "Deleted";
        };
        if ("auth".equals(root) && segments.length >= 5 && "admin".equals(segments[3])) {
            String action = switch (verb) {
                case "signin" -> "Admin Login";
                case "signup" -> "Admin Signup";
                case "reset-password" -> "Password Reset";
                case "forgot-password" -> "Password Recovery";
                case "verify-otp" -> "OTP Verification";
                case "resend-otp" -> "OTP Resend";
                default -> "Authentication Activity";
            };
            return new Action("Authentication", action, "Portal", null);
        }
        if ("customer-onboarding".equals(root)) return new Action("Customer Onboarding", "Portal Setup", "Portal", null);
        if ("customers".equals(root)) {
            String customerId = segments.length > 3 && segments[3].matches("C[0-9]{6,}") ? segments[3] : null;
            if (segments.length > 4 && "kyc".equals(segments[4])) return new Action("KYC & eKYC", "KYC Case Created", "Txn", customerId);
            if (segments.length > 4 && "kyc-status".equals(segments[4])) return new Action("KYC & eKYC", "KYC Status Advanced", "Txn", customerId);
            if (segments.length > 4 && "documents".equals(segments[4])) return new Action("Customer Management", "Customer Document " + operation, "Txn", customerId);
            if (segments.length > 4 && "branch-transfer".equals(segments[4])) return new Action("Customer Management", "Customer Branch Changed", "Txn", customerId);
            if ("import".equals(verb)) return new Action("Customer Management", "Customer Import", "Txn", null);
            if ("activity".equals(verb)) return new Action("Customer Management", "Customer Activity Added", "Txn", customerId);
            if (segments.length > 4 && "portal-onboarding".equals(segments[4])) return new Action("Customer Onboarding", "Customer Portal Invitation", "Portal", customerId);
            return new Action("Customer Management", "Customer " + operation, "Txn", customerId);
        }
        if ("kyc".equals(root)) {
            String action = switch (verb) {
                case "approve" -> "KYC Case Approved";
                case "reject" -> "KYC Case Rejected";
                case "submit" -> "KYC Case Submitted";
                case "reopen" -> "KYC Case Reopened";
                case "verify" -> path.endsWith("/aadhaar/otp/verify") ? "Aadhaar OTP Verification Requested" : "KYC Verification Requested";
                case "request" -> path.endsWith("/aadhaar/otp/request") ? "Aadhaar OTP Requested" : "KYC Request";
                case "sync" -> "KYC Documents Synced";
                case "search" -> "CKYC Searched";
                case "download" -> "CKYC Downloaded";
                case "upload" -> "CKYC Uploaded";
                case "notes" -> "KYC Notes Updated";
                case "review" -> "KYC Document Reviewed";
                case "signatories", "from-person" -> "Signatories Updated";
                case "consents" -> "KYC Consent Recorded";
                default -> "KYC Case Updated";
            };
            return new Action("KYC & eKYC", action, "Txn", null);
        }
        if ("branches".equals(root)) return new Action("Branch Management", "Branch " + (isAction(verb) ? title(verb) : operation), "Txn", null);
        if ("staff".equals(root)) return new Action("Staff Management", "Staff " + (isAction(verb) ? title(verb) : operation), "Txn", null);
        if ("loan-products".equals(root)) return new Action("Loan Product Master",
                segments.length > 3 && "benchmarks".equals(segments[3]) ? "Benchmark Updated" : "Loan Product " + (isAction(verb) ? title(verb) : operation), "Txn", null);
        if ("document-master".equals(root)) return new Action("Document Master", "Document Master " + ("status".equals(verb) ? "Status Changed" : operation), "Txn", null);
        if ("underwriting".equals(root)) return new Action("AI-Based Underwriting", "Underwriting Assessment Recorded", "Txn", null);
        if ("loan-applications".equals(root) && segments.length > 4 && "approval-actions".equals(segments[4])
                && "start-review".equals(verb))
            return new Action("Loan Approval Workflow", "Approval Review Started", "Txn", null);
        if ("loan-applications".equals(root) && "eligibility-assessment".equals(verb))
            return new Action("Eligibility Calculator", "Eligibility Assessment Saved", "Txn", null);
        if ("loan-applications".equals(root) && segments.length > 5 && "documents".equals(segments[4]) && "DELETE".equalsIgnoreCase(method))
            return new Action("Loan Application", "Loan Document Deleted", "Txn", null);
        if ("loan-applications".equals(root)) return new Action("Loan Application", "Loan Application " + operation, "Txn", null);
        if ("organisation-migration".equals(root)) return new Action("Customer Management", "Organisation Imported", "Txn", null);
        return null;
    }

    private boolean isAction(String verb) {
        return Set.of("activate", "deactivate", "approve", "reject", "reset-password").contains(verb);
    }

    private String title(String value) {
        return Character.toUpperCase(value.charAt(0)) + value.substring(1).replace('-', ' ');
    }
}

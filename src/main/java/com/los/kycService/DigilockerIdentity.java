package com.los.kycService;

import com.los.kycException.KycWorkflowException;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.util.List;

public final class DigilockerIdentity {
    private final String aadhaarDigits;

    public DigilockerIdentity(String aadhaarDigits) {
        this.aadhaarDigits = validDigits(aadhaarDigits);
    }

    public static DigilockerIdentity fromUidaiXml(byte[] xml) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            var document = factory.newDocumentBuilder().parse(new ByteArrayInputStream(xml));
            NodeList uidData = document.getElementsByTagName("UidData");
            if (uidData.getLength() == 1) {
                Element uid = (Element) uidData.item(0);
                NodeList people = uid.getElementsByTagName("Poi");
                if (people.getLength() != 1) return new DigilockerIdentity("");
                return new DigilockerIdentity(uid.getAttribute("uid"));
            }
            Element root = document.getDocumentElement();
            if (!"Certificate".equals(root.getTagName())
                || !List.of("ADHAR", "AADHAAR").contains(root.getAttribute("type"))) {
                return new DigilockerIdentity("");
            }
            NodeList issuedTo = root.getElementsByTagName("IssuedTo");
            if (issuedTo.getLength() != 1) return new DigilockerIdentity("");
            NodeList people = ((Element) issuedTo.item(0)).getElementsByTagName("Person");
            if (people.getLength() != 1) return new DigilockerIdentity("");
            Element person = (Element) people.item(0);
            String personDigits = validDigits(person.getAttribute("uid"));
            String certificateDigits = validDigits(root.getAttribute("number"));
            if (!personDigits.isEmpty() && !certificateDigits.isEmpty()
                && !last4(personDigits).equals(last4(certificateDigits))) {
                return new DigilockerIdentity("");
            }
            if (personDigits.length() == 12 && certificateDigits.length() == 12
                && !personDigits.equals(certificateDigits)) {
                return new DigilockerIdentity("");
            }
            return new DigilockerIdentity(personDigits.length() == 12 ? personDigits
                : certificateDigits.length() == 12 ? certificateDigits
                : !personDigits.isEmpty() ? personDigits : certificateDigits);
        } catch (Exception exception) {
            throw new KycWorkflowException("UIDAI Aadhaar document could not be read");
        }
    }

    public String aadhaarLast4() {
        return last4(aadhaarDigits);
    }

    public boolean matchesFullAadhaar(String expectedAadhaar) {
        return aadhaarDigits.length() == 12 && expectedAadhaar != null
            && aadhaarDigits.equals(expectedAadhaar.replaceAll("[^0-9]", ""));
    }

    public boolean matchesAvailableAadhaar(String expectedAadhaar) {
        if (expectedAadhaar == null) return false;
        String expectedDigits = expectedAadhaar.replaceAll("[^0-9]", "");
        if (expectedDigits.length() != 12) return false;
        return aadhaarDigits.length() == 12 ? aadhaarDigits.equals(expectedDigits)
            : aadhaarDigits.length() == 4 && aadhaarDigits.equals(last4(expectedDigits));
    }

    private static String validDigits(String value) {
        if (value == null) return "";
        String digits = value.replaceAll("[^0-9]", "");
        return digits.length() == 4 || digits.length() == 12 ? digits : "";
    }

    private static String last4(String digits) {
        return digits.length() >= 4 ? digits.substring(digits.length() - 4) : "";
    }
}

package com.los.kycService;

import com.los.kycException.KycWorkflowException;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DigilockerIdentityTest {
    @Test
    void maskedAadhaarDoesNotProveFullNumber() {
        byte[] xml = "<Certificate><CertificateData><KycRes><UidData uid=\"xxxxxxxx1234\"><Poi name=\"Anita Rao\" dob=\"12-03-1990\"/></UidData></KycRes></CertificateData></Certificate>"
            .getBytes(StandardCharsets.UTF_8);
        DigilockerIdentity identity = DigilockerIdentity.fromUidaiXml(xml);

        assertTrue("1234".equals(identity.aadhaarLast4()));
        assertFalse(identity.matchesFullAadhaar("999988881234"));
        assertFalse(identity.matchesFullAadhaar("111122221234"));
        assertTrue(identity.matchesAvailableAadhaar("999988881234"));
        assertFalse(identity.matchesAvailableAadhaar("999988884321"));
    }

    @Test
    void fullAadhaarMatchesEvenWhenNameAndDateDiffer() {
        byte[] xml = """
            <Certificate type="ADHAR" number="999988881234">
              <IssuedBy><Organization name="Unique Identification Authority of India"/></IssuedBy>
              <IssuedTo><Person uid="XXXXXXXX1234" name="Different Name" dob="01-01-2000"/></IssuedTo>
            </Certificate>
            """.getBytes(StandardCharsets.UTF_8);
        DigilockerIdentity identity = DigilockerIdentity.fromUidaiXml(xml);

        assertTrue(identity.matchesFullAadhaar("999988881234"));
        assertFalse(identity.matchesFullAadhaar("111122221234"));
        assertTrue(identity.matchesAvailableAadhaar("999988881234"));
        assertFalse(identity.matchesAvailableAadhaar("111122221234"));
    }

    @Test
    void rejectsExternalEntities() {
        byte[] xml = "<!DOCTYPE x [<!ENTITY secret SYSTEM 'file:///private'>]><UidData uid=\"xxxx1234\"><Poi name=\"&secret;\"/></UidData>"
            .getBytes(StandardCharsets.UTF_8);
        assertThrows(KycWorkflowException.class, () -> DigilockerIdentity.fromUidaiXml(xml));
    }
}

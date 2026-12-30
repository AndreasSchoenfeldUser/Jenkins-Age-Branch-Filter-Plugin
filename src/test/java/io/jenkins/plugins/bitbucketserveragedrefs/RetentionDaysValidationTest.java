package io.jenkins.plugins.bitbucketserveragedrefs;

import static org.junit.Assert.assertEquals;

import hudson.util.FormValidation;
import org.junit.Test;

/** Prüft die Eingabeprüfung für das Feld {@code retentionDays} ohne Jenkins-Instanz. */
public class RetentionDaysValidationTest {

    @Test
    public void acceptsPositiveNumber() {
        assertEquals(FormValidation.Kind.OK, check("30"));
    }

    @Test
    public void rejectsZeroAndNegativeNumbers() {
        assertEquals(FormValidation.Kind.ERROR, check("0"));
        assertEquals(FormValidation.Kind.ERROR, check("-1"));
    }

    @Test
    public void rejectsEmptyValueAndText() {
        assertEquals(FormValidation.Kind.ERROR, check(""));
        assertEquals(FormValidation.Kind.ERROR, check("abc"));
    }

    private static FormValidation.Kind check(String value) {
        return new BitbucketServerAgedRefsTrait.DescriptorImpl().doCheckRetentionDays(value).kind;
    }
}

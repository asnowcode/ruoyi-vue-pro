package cn.iocoder.yudao.module.personnel.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDate;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

class PersonnelCodeNormalizeUtilsTest {

    @Test
    void naturalKeysRemoveSpacesAndHyphensAndUppercase() {
        assertEquals("AB123X", PersonnelCodeNormalizeUtils.normalizeNaturalKey(" a-b\t12 3x\n"));
        assertEquals("AB12", PersonnelCodeNormalizeUtils.normalizeNaturalKey("a b　1-2"));
    }

    @Test
    void uppercaseDoesNotDependOnDefaultLocale() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            assertEquals("ID123", PersonnelCodeNormalizeUtils.normalizeNaturalKey("id-123"));
            assertEquals("Chinese", PersonnelCodeNormalizeUtils.normalizeNationality("China"));
        } finally {
            Locale.setDefault(previous);
        }
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"  ", "\t\n"})
    void blankValuesBecomeNull(String value) {
        assertNull(PersonnelCodeNormalizeUtils.normalizeNaturalKey(value));
        assertNull(PersonnelCodeNormalizeUtils.normalizeNationality(value));
        assertNull(PersonnelCodeNormalizeUtils.birthDateFromChinaId(value));
    }

    @ParameterizedTest
    @ValueSource(strings = {"中国", "中方", "China", "CN", "Chinese", " chinese "})
    void chineseNationalityAliases(String value) {
        assertEquals("Chinese", PersonnelCodeNormalizeUtils.normalizeNationality(value));
    }

    @Test
    void otherNationalitiesAreTrimmedAndPreserved() {
        assertEquals("Niger", PersonnelCodeNormalizeUtils.normalizeNationality(" Niger "));
    }

    @Test
    void extractsFullBirthDateFromNormalizedEighteenDigitId() {
        assertEquals(LocalDate.of(1949, 12, 31),
                PersonnelCodeNormalizeUtils.birthDateFromChinaId(" 110105-19491231-002x "));
        assertEquals(LocalDate.of(2000, 2, 29),
                PersonnelCodeNormalizeUtils.birthDateFromChinaId("110105200002290021"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"110105491231002", "not-an-id", "11010519491231002A"})
    void absentEighteenDigitIdReturnsNullForImportFallback(String value) {
        assertNull(PersonnelCodeNormalizeUtils.birthDateFromChinaId(value));
    }

    @ParameterizedTest
    @ValueSource(strings = {"110105200102290021", "110101199013011234", "110101199000011234"})
    void impossibleCalendarDateReturnsNullForImportFallback(String value) {
        assertNull(PersonnelCodeNormalizeUtils.birthDateFromChinaId(value));
    }

    @Test
    void fullWidthCharactersAndDashVariantsNormalizeLikeAscii() {
        assertEquals("E12", PersonnelCodeNormalizeUtils.normalizeNaturalKey("Ｅ－12"));
        assertEquals("E12", PersonnelCodeNormalizeUtils.normalizeNaturalKey("e–1２"));
        assertEquals(LocalDate.of(1990, 1, 1),
                PersonnelCodeNormalizeUtils.birthDateFromChinaId("１１０１０１１９９００１０１１２３Ｘ"));
    }

}

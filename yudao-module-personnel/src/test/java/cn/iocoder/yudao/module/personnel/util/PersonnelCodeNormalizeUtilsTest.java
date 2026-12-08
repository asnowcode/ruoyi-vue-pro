package cn.iocoder.yudao.module.personnel.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
        assertEquals("ON_HOLD", PersonnelCodeNormalizeUtils.normalizeDutyStatus(value));
        assertEquals("International", PersonnelCodeNormalizeUtils.normalizeNationalityBucket(value));
        assertNull(PersonnelCodeNormalizeUtils.birthDateFromChinaId(value));
    }

    @ParameterizedTest
    @ValueSource(strings = {"中国", "中方", "China", "CN", "Chinese", " chinese "})
    void chineseNationalityAliases(String value) {
        assertEquals("Chinese", PersonnelCodeNormalizeUtils.normalizeNationality(value));
    }

    @Test
    void otherNationalitiesAreTrimmedAndPreserved() {
        assertEquals("French", PersonnelCodeNormalizeUtils.normalizeNationality(" French "));
    }

    @ParameterizedTest
    @ValueSource(strings = {"尼日尔", "尼方", "Niger", "NE", "nigerien", " Nigerien "})
    void nigerienNationalityAliases(String raw) {
        assertEquals("Nigerien", PersonnelCodeNormalizeUtils.normalizeNationality(raw));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Nigérien", "Nigérienne", "NÍGÉRIEN", "Nigérien", "Nígérïènne"})
    void accentedNigerienAliasesNormalizeAndBucketAsNigerien(String raw) {
        assertEquals("Nigerien", PersonnelCodeNormalizeUtils.normalizeNationality(raw));
        assertEquals("Nigerien", PersonnelCodeNormalizeUtils.normalizeNationalityBucket(raw));
    }

    @ParameterizedTest
    @CsvSource({"ON_DUTY,ON_DUTY_DAY", "on_duty,ON_DUTY_DAY", " on duty ,ON_DUTY_DAY", "当班,ON_DUTY_DAY", "在岗,ON_DUTY_DAY",
            "ON_DUTY_DAY,ON_DUTY_DAY", "白班,ON_DUTY_DAY", "on duty night,ON_DUTY_NIGHT", "在岗（夜班）,ON_DUTY_NIGHT",
            "ON_HOLD,ON_HOLD", "ON_LEAVE,ON_LEAVE", "on_leave,ON_LEAVE", " on leave ,ON_LEAVE", "休假,ON_LEAVE", "休假中,ON_LEAVE",
            "On Vacation,ON_LEAVE", "Vacation,ON_LEAVE", "on_vacation,ON_LEAVE",
            "STANDBY,ON_HOLD", " standby ,ON_HOLD", "待命,ON_HOLD", " Custom status ,ON_HOLD",
            "在岗（白班）(On Duty - Day),ON_DUTY_DAY", "在岗（夜班）(On Duty - Night),ON_DUTY_NIGHT",
            "休假 (On Leave),ON_LEAVE", "待命 (On Hold),ON_HOLD"})
    void normalizesFourDutyStates(String raw, String expected) {
        assertEquals(expected, PersonnelCodeNormalizeUtils.normalizeDutyStatus(raw));
    }

    @ParameterizedTest
    @CsvSource({"中国,Chinese", "中方,Chinese", "China,Chinese", "CN,Chinese", " chinese ,Chinese",
            "尼日尔,Nigerien", "尼方,Nigerien", "Niger,Nigerien", "NE,Nigerien", " nigerien ,Nigerien",
            "印度,International", "French,International", "International,International", "Unknown,International"})
    void nationalityBucketsMatchFrontendAliases(String raw, String expected) {
        assertEquals(expected, PersonnelCodeNormalizeUtils.normalizeNationalityBucket(raw));
    }

    @ParameterizedTest
    @CsvSource({"12 34-56 78.0,+22712345678", "00227 12345678,+22712345678",
            "22712345678,+22712345678", "+86 138-0000-0000,+8613800000000", "1234567,+2271234567",
            "+1234567,+1234567", "+123456789012345,+123456789012345"})
    void normalizesPhoneNumbers(String input, String expected) {
        assertEquals(expected, PersonnelCodeNormalizeUtils.normalizePhoneNo(input));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "123456", "12AB5678", "+123456", "+1234567890123456", "1234567890123", "++22712345678", "去GW48井队"})
    void invalidPhoneNumbersUseTheDedicatedError(String input) {
        var error = assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> PersonnelCodeNormalizeUtils.normalizePhoneNo(input));
        assertEquals(cn.iocoder.yudao.module.personnel.enums.ErrorCodeConstants.EMPLOYEE_PHONE_FORMAT_INVALID.getCode(), error.getCode());
    }

    @ParameterizedTest
    @CsvSource({"中国（Chinese）,Chinese", "尼日尔 ( Nigerien ),Nigerien", "巴基斯坦(Pakistani),Pakistani",
            "印度（Indian）,Indian", "尼日利亚(Nigerian),Nigerian", "苏丹(Sudanese),Sudanese", "埃及(Egyptian),Egyptian"})
    void normalizesSevenNationalityLabels(String input, String expected) {
        assertEquals(expected, PersonnelCodeNormalizeUtils.normalizeNationality(input));
    }

    @ParameterizedTest
    @CsvSource({"CPDGE,CPTDC", " cpdge ,CPTDC", "CPTDC(北京富鼎),CPTDC", "CPTDC（北京富鼎）,CPTDC", " SINOPEC ,SINOPEC"})
    void normalizesCompanyNames(String input, String expected) {
        assertEquals(expected, PersonnelCodeNormalizeUtils.normalizeCompany(input));
    }

    @ParameterizedTest
    @CsvSource({"自有/直编,OWN_DIRECT", "自有／直编,OWN_DIRECT", "自有直管,OWN_DIRECT", " own_direct ,OWN_DIRECT",
            "部门直管承包商,DEPT_MANAGED_CONTRACTOR", "dept_managed_contractor,DEPT_MANAGED_CONTRACTOR",
            "纯承包商/属地管理,PURE_CONTRACTOR", "纯承包商,PURE_CONTRACTOR", "pure_contractor,PURE_CONTRACTOR",
            "UNKNOWN,UNKNOWN"})
    void normalizesPersonnelTypes(String input, String expected) {
        assertEquals(expected, PersonnelCodeNormalizeUtils.normalizePersonnelType(input));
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

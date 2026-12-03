package cn.iocoder.yudao.module.personnel.service.cnprofile;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.biz.system.dict.dto.DictDataRespDTO;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.module.personnel.controller.admin.cnprofile.vo.PersonnelCnProfileSaveReqVO;
import cn.iocoder.yudao.module.personnel.controller.admin.cnprofile.vo.PersonnelCnReportExcelVO;
import cn.iocoder.yudao.module.personnel.dal.dataobject.cnprofile.PersonnelEmployeeCnProfileDO;
import cn.iocoder.yudao.module.personnel.dal.dataobject.employee.PersonnelEmployeeDO;
import cn.iocoder.yudao.module.personnel.dal.mysql.cnprofile.PersonnelEmployeeCnProfileMapper;
import cn.iocoder.yudao.module.personnel.dal.mysql.employee.PersonnelEmployeeMapper;
import cn.iocoder.yudao.module.personnel.service.security.PersonnelAccessGuard;
import cn.iocoder.yudao.module.personnel.util.PersonnelSensitiveFieldUtils;
import cn.iocoder.yudao.module.system.api.dict.DictDataApi;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.mzt.logapi.starter.annotation.LogRecord;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.io.IOException;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.personnel.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.personnel.enums.LogRecordConstants.*;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.DICT_DATA_NOT_ENABLE;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.DICT_DATA_NOT_EXISTS;

@Service
@Validated
public class PersonnelCnProfileServiceImpl implements PersonnelCnProfileService {

    @Resource private PersonnelEmployeeCnProfileMapper profileMapper;
    @Resource private PersonnelEmployeeMapper employeeMapper;
    @Resource private PersonnelAccessGuard accessGuard;
    @Resource private DictDataApi dictDataApi;

    @Override
    public PersonnelEmployeeCnProfileDO getCnProfileByEmployee(Long employeeId) {
        return profileMapper.selectOne(PersonnelEmployeeCnProfileDO::getEmployeeId, employeeId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveCnProfile(PersonnelCnProfileSaveReqVO reqVO) {
        PersonnelEmployeeDO employee = accessGuard.assertCanHrEditEmployee(reqVO.getEmployeeId());
        if (!"Chinese".equals(employee.getNationality())) {
            throw exception(CN_PROFILE_NATIONALITY_INVALID);
        }
        PersonnelEmployeeCnProfileDO profile = BeanUtils.toBean(reqVO, PersonnelEmployeeCnProfileDO.class);
        profile.setPersonnelAttribute(StrUtil.trim(profile.getPersonnelAttribute()));
        profile.setEnterpriseName(StrUtil.trimToNull(profile.getEnterpriseName()));
        profile.setHrAffiliatedUnit(StrUtil.trimToNull(profile.getHrAffiliatedUnit()));
        profile.setRotationCycle(StrUtil.trimToNull(profile.getRotationCycle()));
        profile.setReportedCampName(StrUtil.trimToNull(profile.getReportedCampName()));
        validateProfile(profile);
        PersonnelEmployeeCnProfileDO old = getCnProfileByEmployee(profile.getEmployeeId());
        if (old == null) {
            profileMapper.insert(profile);
        } else {
            profile.setDomesticPhone(PersonnelSensitiveFieldUtils.keepStoredIfMasked(
                    profile.getDomesticPhone(), old.getDomesticPhone()));
            profile.setId(old.getId());
            profileMapper.update(profile, new LambdaUpdateWrapper<PersonnelEmployeeCnProfileDO>()
                    .eq(PersonnelEmployeeCnProfileDO::getId, old.getId())
                    .set(profile.getEnterpriseName() == null, PersonnelEmployeeCnProfileDO::getEnterpriseName, null)
                    .set(profile.getHrAffiliatedUnit() == null, PersonnelEmployeeCnProfileDO::getHrAffiliatedUnit, null)
                    .set(profile.getRotationCycle() == null, PersonnelEmployeeCnProfileDO::getRotationCycle, null)
                    .set(profile.getReportedCampName() == null, PersonnelEmployeeCnProfileDO::getReportedCampName, null)
                    .set(profile.getHostCountryRegion() == null, PersonnelEmployeeCnProfileDO::getHostCountryRegion, null)
                    .set(profile.getHostCountryCity() == null, PersonnelEmployeeCnProfileDO::getHostCountryCity, null)
                    .set(profile.getDepartureAbroadDate() == null, PersonnelEmployeeCnProfileDO::getDepartureAbroadDate, null)
                    .set(profile.getDomesticProvince() == null, PersonnelEmployeeCnProfileDO::getDomesticProvince, null)
                    .set(profile.getDomesticAddress() == null, PersonnelEmployeeCnProfileDO::getDomesticAddress, null)
                    .set(profile.getRemarks() == null, PersonnelEmployeeCnProfileDO::getRemarks, null));
        }
    }

    @Override
    public void validateProfile(PersonnelEmployeeCnProfileDO profile) {
        validateAttribute(profile.getPersonnelAttribute());
        if (Set.of("NON_CNPC", "CENTRAL_SOE", "PRIVATE_ENTERPRISE").contains(profile.getPersonnelAttribute())
                && StrUtil.isBlank(profile.getEnterpriseName())) {
            throw exception(CN_PROFILE_ENTERPRISE_NAME_REQUIRED);
        }
        if (Boolean.TRUE.equals(profile.getIsInProjectCountry()) && StrUtil.isBlank(profile.getReportedCampName())) {
            throw exception(CN_PROFILE_REPORTED_CAMP_REQUIRED);
        }
    }

    private void validateAttribute(String attribute) {
        try {
            dictDataApi.validateDictDataList("personnel_cn_attribute", List.of(attribute));
        } catch (ServiceException ex) {
            if (DICT_DATA_NOT_EXISTS.getCode().equals(ex.getCode()) || DICT_DATA_NOT_ENABLE.getCode().equals(ex.getCode())) {
                throw exception(CN_PROFILE_ATTRIBUTE_INVALID);
            }
            throw ex;
        }
    }

    @Override
    @LogRecord(type = PERSONNEL_CN_PROFILE_TYPE, subType = PERSONNEL_CN_PROFILE_EXPORT_CN_REPORT_SUB_TYPE,
            bizNo = "0", success = "导出中方上报表")
    public void exportCnReport(HttpServletResponse response) throws IOException {
        List<PersonnelCnReportExcelVO> rows = employeeMapper.selectCnReport();
        LocalDate today = LocalDate.now(ZoneId.of("Africa/Niamey"));
        Map<String, String> attributes = dictDataApi.getDictDataList("personnel_cn_attribute").stream()
                .collect(Collectors.toMap(DictDataRespDTO::getValue, DictDataRespDTO::getLabel));
        for (PersonnelCnReportExcelVO row : rows) {
            row.setPersonnelAttribute(attributes.getOrDefault(row.getPersonnelAttribute(), row.getPersonnelAttribute()));
            row.setName(StrUtil.blankToDefault(row.getChineseName(), row.getEnglishName()));
            row.setSexLabel(row.getSex() == null ? "未知" : switch (row.getSex()) {
                case 1 -> "男";
                case 2 -> "女";
                default -> "未知";
            });
            if (row.getBirthDate() != null) {
                row.setAge(Period.between(row.getBirthDate(), today).getYears());
                row.setBirthYearMonth(row.getBirthDate().format(DateTimeFormatter.ofPattern("yyyy-MM")));
            }
            boolean inCountry = Boolean.TRUE.equals(row.getIsInProjectCountry());
            row.setInProjectCountryLabel(inCountry ? "是" : "否");
            if (!inCountry) {
                row.setReportedCampName(null);
            }
        }
        ExcelUtils.write(response, "中方上报表.xlsx", "中方上报表", PersonnelCnReportExcelVO.class, rows);
    }

}

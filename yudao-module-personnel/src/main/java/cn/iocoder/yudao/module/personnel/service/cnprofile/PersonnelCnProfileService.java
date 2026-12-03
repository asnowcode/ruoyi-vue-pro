package cn.iocoder.yudao.module.personnel.service.cnprofile;

import cn.iocoder.yudao.module.personnel.controller.admin.cnprofile.vo.PersonnelCnProfileSaveReqVO;
import cn.iocoder.yudao.module.personnel.dal.dataobject.cnprofile.PersonnelEmployeeCnProfileDO;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

import java.io.IOException;
import java.util.Map;

public interface PersonnelCnProfileService {

    PersonnelEmployeeCnProfileDO getCnProfileByEmployee(Long employeeId);

    void saveCnProfile(@Valid PersonnelCnProfileSaveReqVO reqVO);

    void validateProfile(PersonnelEmployeeCnProfileDO profile);

    void validateProfile(PersonnelEmployeeCnProfileDO profile, Map<String, RuntimeException> attributeValidations);

    void exportCnReport(HttpServletResponse response) throws IOException;

}

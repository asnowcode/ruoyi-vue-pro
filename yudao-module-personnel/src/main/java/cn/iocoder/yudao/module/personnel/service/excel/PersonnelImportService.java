package cn.iocoder.yudao.module.personnel.service.excel;

import cn.iocoder.yudao.module.personnel.controller.admin.employee.vo.PersonnelImportCommitReqVO;
import cn.iocoder.yudao.module.personnel.controller.admin.employee.vo.PersonnelImportCommitRespVO;
import cn.iocoder.yudao.module.personnel.controller.admin.employee.vo.PersonnelImportPreviewRespVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

public interface PersonnelImportService {
    PersonnelImportPreviewRespVO previewImport(MultipartFile file, String templateType, Long defaultDeptId) throws IOException;

    PersonnelImportCommitRespVO commitImport(MultipartFile file, String templateType, Long defaultDeptId,
                                             @Valid @NotNull PersonnelImportCommitReqVO payload) throws IOException;
}

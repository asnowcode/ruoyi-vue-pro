package cn.iocoder.yudao.module.personnel.service.excel;

import cn.iocoder.yudao.module.personnel.controller.admin.employee.vo.*;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;

public interface PersonnelImportService {
    PersonnelImportPreviewRespVO previewImport(MultipartFile file) throws IOException;
    PersonnelImportCommitRespVO commitImport(MultipartFile file, String expectedFileSha256) throws IOException;
}

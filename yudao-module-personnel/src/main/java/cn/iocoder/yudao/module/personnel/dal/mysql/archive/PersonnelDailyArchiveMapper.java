package cn.iocoder.yudao.module.personnel.dal.mysql.archive;

import cn.iocoder.yudao.module.personnel.dal.dataobject.archive.PersonnelDailyArchiveDO;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import org.apache.ibatis.annotations.Mapper;
import java.time.LocalDate;

@Mapper
public interface PersonnelDailyArchiveMapper extends BaseMapperX<PersonnelDailyArchiveDO> {

    default Long countByArchiveDate(LocalDate archiveDate) {
        return selectCount(PersonnelDailyArchiveDO::getArchiveDate, archiveDate);
    }
}

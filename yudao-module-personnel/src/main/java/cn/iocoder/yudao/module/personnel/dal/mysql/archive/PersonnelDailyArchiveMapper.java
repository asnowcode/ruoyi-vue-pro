package cn.iocoder.yudao.module.personnel.dal.mysql.archive;

import cn.iocoder.yudao.module.personnel.dal.dataobject.archive.PersonnelDailyArchiveDO;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import org.apache.ibatis.annotations.Mapper;
import java.time.LocalDate;
import java.util.List;

@Mapper
public interface PersonnelDailyArchiveMapper extends BaseMapperX<PersonnelDailyArchiveDO> {
    default List<Long> selectExistingEmployeeIdsByDate(LocalDate archiveDate) {
        return selectList(new LambdaQueryWrapperX<PersonnelDailyArchiveDO>()
                .select(PersonnelDailyArchiveDO::getEmployeeId)
                .eq(PersonnelDailyArchiveDO::getArchiveDate, archiveDate)).stream()
                .map(PersonnelDailyArchiveDO::getEmployeeId).toList();
    }

    default Long countByArchiveDate(LocalDate archiveDate) {
        return selectCount(PersonnelDailyArchiveDO::getArchiveDate, archiveDate);
    }
}

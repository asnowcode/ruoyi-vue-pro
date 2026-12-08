package cn.iocoder.yudao.module.personnel.job;

import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.framework.quartz.core.handler.JobHandler;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.job.TenantJob;
import cn.iocoder.yudao.module.personnel.dal.dataobject.archive.PersonnelDailyArchiveDO;
import cn.iocoder.yudao.module.personnel.dal.dataobject.employee.PersonnelEmployeeDO;
import cn.iocoder.yudao.module.personnel.dal.mysql.archive.PersonnelDailyArchiveMapper;
import cn.iocoder.yudao.module.personnel.dal.mysql.employee.PersonnelEmployeeMapper;
import cn.iocoder.yudao.module.personnel.util.PersonnelClock;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.sql.SQLException;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;

@Component
@Slf4j
public class PersonnelDailyArchiveJob implements JobHandler {
    @Resource private PersonnelEmployeeMapper employeeMapper;
    @Resource private PersonnelDailyArchiveMapper archiveMapper;
    @Resource private DeptApi deptApi;
    @Resource private PersonnelClock clock;
    @Resource private PlatformTransactionManager transactionManager;

    @Override
    @TenantJob
    public String execute(String param) {
        var now = clock.now();
        if (now.toLocalTime().isBefore(LocalTime.of(21, 0))) {
            return "SKIPPED_OUT_OF_WINDOW";
        }
        long started = System.nanoTime();
        // Start the transaction inside TenantJob so each tenant owns its complete snapshot transaction.
        // Catch outside TransactionTemplate so any partial batch is rolled back before returning ALREADY_ARCHIVED.
        try {
            return DataPermissionUtils.executeIgnore(() -> new TransactionTemplate(transactionManager).execute(status -> {
                var today = now.toLocalDate();
                if (archiveMapper.countByArchiveDate(today) > 0) {
                    return "ALREADY_ARCHIVED";
                }
                var employees = employeeMapper.selectList(new LambdaQueryWrapper<PersonnelEmployeeDO>()
                        .eq(PersonnelEmployeeDO::getEmploymentStatus, "ACTIVE").orderByAsc(PersonnelEmployeeDO::getId));
                if (employees.isEmpty()) {
                    // 无在册员工的租户不归档，也不发“昨日归档缺失”告警，避免淹没真实缺失告警
                    return "NO_EMPLOYEES";
                }
                if (archiveMapper.countByArchiveDate(today.minusDays(1)) == 0) {
                    log.warn("Personnel archive missing: tenantId={}, watDate={}", TenantContextHolder.getRequiredTenantId(), today.minusDays(1));
                }
                boolean late = !now.toLocalTime().isBefore(LocalTime.of(21, 5));
                var names = new HashMap<Long, String[]>();
                var rows = new ArrayList<PersonnelDailyArchiveDO>();
                for (var employee : employees) {
                    var org = names.computeIfAbsent(employee.getDeptId(), id -> {
                        var dept = deptApi.getDept(id);
                        boolean section = deptApi.getParentDeptList(id).stream().anyMatch(parent -> "生产部".equals(parent.getName()));
                        return new String[]{section ? "生产部" : dept == null ? "" : dept.getName(), section && dept != null ? dept.getName() : null};
                    });
                    var row = BeanUtils.toBean(employee, PersonnelDailyArchiveDO.class);
                    row.setId(null);
                    row.setEmployeeId(employee.getId());
                    row.setArchiveDate(today);
                    row.setDepartmentName(org[0]);
                    row.setSectionName(org[1]);
                    row.setAgeOnDate(clock.ageOn(employee.getBirthDate(), today));
                    row.setCapturedAt(now);
                    row.setIsLate(late);
                    row.setTenantId(TenantContextHolder.getRequiredTenantId());
                    rows.add(row);
                }
                archiveMapper.insertBatch(rows);
                log.info("Personnel archive: watDate={}, jvmZone={}, rowCount={}, durationMs={}, isLate={}",
                        today, ZoneId.systemDefault(), rows.size(), (System.nanoTime() - started) / 1_000_000, late);
                return "ARCHIVED:" + rows.size();
            }));
        } catch (RuntimeException ex) {
            if (isDuplicateKey(ex)) {
                log.info("Personnel archive already written concurrently: tenantId={}, watDate={}",
                        TenantContextHolder.getRequiredTenantId(), now.toLocalDate());
                return "ALREADY_ARCHIVED";
            }
            throw ex;
        }
    }

    /**
     * BaseMapperX.insertBatch delegates to Db.saveBatch, which throws raw MyBatis PersistenceException
     * wrapping SQLSTATE 23505 (unique_violation) without Spring's DuplicateKeyException translation;
     * match both so overlapping archive runs return ALREADY_ARCHIVED in both JDBC batch and translated paths.
     */
    private static boolean isDuplicateKey(Throwable ex) {
        for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
            if (cause instanceof DuplicateKeyException) {
                return true;
            }
            if (cause instanceof SQLException sql) {
                for (SQLException next = sql; next != null; next = next.getNextException()) {
                    if ("23505".equals(next.getSQLState())) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}

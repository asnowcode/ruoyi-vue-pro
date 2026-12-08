package cn.iocoder.yudao.module.personnel.job;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.personnel.PersonnelV2TestSupport;
import cn.iocoder.yudao.module.personnel.service.security.PersonnelScope;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import java.time.*;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Import(PersonnelDailyArchiveJob.class)
class PersonnelDailyArchiveJobTest extends PersonnelV2TestSupport {
    @Resource private PersonnelDailyArchiveJob job;

    @Test
    void skipsBefore21AndAfterMidnightWithoutBackfillingYesterday() {
        insert("E1");
        for (var time : List.of(TODAY.atStartOfDay(), TODAY.atTime(20, 59, 59),
                TODAY.plusDays(1).atStartOfDay(), TODAY.plusDays(1).atTime(0, 5))) {
            when(clock.now()).thenReturn(time);
            assertEquals("SKIPPED_OUT_OF_WINDOW", job.execute(null));
            assertEquals(0, archiveMapper.selectList().size());
        }
    }

    @Test
    void archivesAllActiveWithoutLoginOrReadScopeAndSameDayRerunIsImmutable() {
        var first = insert("E1"); insert("E2"); var third = insert("E3");
        service.demobilizeEmployee(third.getId());
        first.setDeptId(50108L); first.setDutyStatus("ON_LEAVE"); employeeMapper.updateById(first);
        when(deptApi.getDept(50108L)).thenReturn(new DeptRespDTO().setId(50108L).setName("运行路"));
        when(deptApi.getParentDeptList(50108L)).thenReturn(List.of(new DeptRespDTO().setId(50102L).setName("生产部")));
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
        when(scopeResolver.resolve()).thenReturn(PersonnelScope.NONE);
        assertTrue(employeeMapper.selectList().isEmpty());
        when(clock.now()).thenReturn(TODAY.atTime(21, 0));
        assertEquals("ARCHIVED:2", job.execute(null));
        var rows = archiveMapper.selectList(); assertEquals(2, rows.size());
        var row = rows.stream().filter(value -> first.getId().equals(value.getEmployeeId())).findFirst().orElseThrow();
        assertEquals(TODAY, row.getArchiveDate()); assertEquals(52, row.getAgeOnDate());
        assertEquals("生产部", row.getDepartmentName()); assertEquals("运行路", row.getSectionName());
        assertEquals("ON_LEAVE", row.getDutyStatus()); assertFalse(row.getIsLate());
        assertEquals(TODAY.atTime(21, 0), row.getCapturedAt()); assertEquals(1L, row.getTenantId());
        assertNotEquals(first.getId(), row.getId());
        when(clock.now()).thenReturn(TODAY.atTime(23, 30));
        assertEquals("ALREADY_ARCHIVED", job.execute(null)); assertEquals(rows, archiveMapper.selectList());
        TenantContextHolder.setTenantId(2L);
        assertEquals("NO_EMPLOYEES", job.execute(null)); assertTrue(archiveMapper.selectList().isEmpty());
        TenantContextHolder.setTenantId(1L);
        when(clock.now()).thenReturn(TODAY.plusDays(1).atTime(21, 30));
        assertEquals("ARCHIVED:2", job.execute(null));
        assertEquals(4, archiveMapper.selectList().size());
        assertTrue(archiveMapper.selectList().stream().filter(value -> value.getArchiveDate().equals(TODAY.plusDays(1)))
                .allMatch(value -> value.getIsLate() && value.getAgeOnDate() == 52));
    }

    @Test
    void fiveMinuteBoundaryMarksLateAndUsesCapturedWatDate() {
        insert("E1");
        when(clock.now()).thenReturn(TODAY.atTime(21, 4, 59));
        assertEquals("ARCHIVED:1", job.execute(null)); assertFalse(archiveMapper.selectList().getFirst().getIsLate());
        when(clock.now()).thenReturn(TODAY.plusDays(1).atTime(21, 5));
        assertEquals("ARCHIVED:1", job.execute(null));
        assertTrue(archiveMapper.selectList().stream().filter(value -> value.getArchiveDate().equals(TODAY.plusDays(1)))
                .findFirst().orElseThrow().getIsLate());
    }

    @Test
    void emptyTenantSkipsArchiveWithoutMissingYesterdayNoise() {
        // R1 finding K：无人租户不得每半小时刷“归档缺失”告警，淹没真实告警
        var appender = new ch.qos.logback.core.read.ListAppender<ch.qos.logback.classic.spi.ILoggingEvent>();
        appender.start();
        var logger = (ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger(PersonnelDailyArchiveJob.class);
        logger.addAppender(appender);
        try {
            when(clock.now()).thenReturn(TODAY.atTime(21, 0));
            TenantContextHolder.setTenantId(2L);
            assertEquals("NO_EMPLOYEES", job.execute(null));
            assertTrue(archiveMapper.selectList().isEmpty());
            assertTrue(appender.list.stream().noneMatch(event ->
                    event.getFormattedMessage().contains("Personnel archive missing")));
            TenantContextHolder.setTenantId(1L);
            insert("E1"); // 有人的租户昨天没归档时仍然必须告警
            assertEquals("ARCHIVED:1", job.execute(null));
            assertTrue(appender.list.stream().anyMatch(event ->
                    event.getFormattedMessage().contains("Personnel archive missing")));
        } finally {
            logger.detachAppender(appender);
        }
    }

    @Test
    void failedBatchRollsBackAllRowsAndNextScheduledRunCanRetry() {
        insert("E1"); var second = insert("E2");
        second.setBirthDate(LocalDate.of(1980, 1, 1)); employeeMapper.updateById(second);
        when(clock.now()).thenReturn(TODAY.atTime(21, 0));
        when(clock.ageOn(second.getBirthDate(), TODAY)).thenReturn(null);
        assertThrows(RuntimeException.class, () -> job.execute(null));
        assertEquals(0, archiveMapper.selectList().size());
        when(clock.ageOn(second.getBirthDate(), TODAY)).thenReturn(46);
        when(clock.now()).thenReturn(TODAY.atTime(21, 30));
        assertEquals("ARCHIVED:2", job.execute(null)); assertEquals(2, archiveMapper.selectList().size());
        assertTrue(archiveMapper.selectList().stream().allMatch(row -> row.getIsLate()));
    }

    @Test
    void archivesGracefullyWhenDepartmentLookupReturnsNull() {
        var nonSection = insert("E1");
        var section = insert("E2");
        section.setDeptId(50108L); employeeMapper.updateById(section);
        when(deptApi.getDept(nonSection.getDeptId())).thenReturn(null);
        when(deptApi.getDept(50108L)).thenReturn(null);
        when(deptApi.getParentDeptList(50108L)).thenReturn(List.of(new DeptRespDTO().setId(50102L).setName("生产部")));
        when(clock.now()).thenReturn(TODAY.atTime(21, 0));
        assertEquals("ARCHIVED:2", job.execute(null));
        var rows = archiveMapper.selectList();
        var nonSectionRow = rows.stream().filter(r -> nonSection.getId().equals(r.getEmployeeId())).findFirst().orElseThrow();
        var sectionRow = rows.stream().filter(r -> section.getId().equals(r.getEmployeeId())).findFirst().orElseThrow();
        assertEquals("", nonSectionRow.getDepartmentName()); assertNull(nonSectionRow.getSectionName());
        assertEquals("生产部", sectionRow.getDepartmentName()); assertNull(sectionRow.getSectionName());
    }

    @Test
    void overlappingRunHittingUniqueIndexReturnsAlreadyArchivedWithoutPartialRows() {
        // R2-E: concurrent manual + scheduled runs both pass countByArchiveDate == 0;
        // the losing insertBatch hits uk_pda_date_employee and must roll back cleanly and return ALREADY_ARCHIVED.
        var first = insert("E1"); var second = insert("E2");
        service.demobilizeEmployee(first.getId());
        when(clock.now()).thenReturn(TODAY.atTime(21, 0));
        assertEquals("ARCHIVED:1", job.execute(null));
        service.reactivateEmployee(first.getId());

        var racingMapper = mock(cn.iocoder.yudao.module.personnel.dal.mysql.archive.PersonnelDailyArchiveMapper.class,
                org.mockito.AdditionalAnswers.delegatesTo(archiveMapper));
        doReturn(0L).when(racingMapper).countByArchiveDate(TODAY);
        org.springframework.test.util.ReflectionTestUtils.setField(job, "archiveMapper", racingMapper);
        try {
            assertEquals("ALREADY_ARCHIVED", job.execute(null));
            doThrow(new org.springframework.dao.DuplicateKeyException("uk_pda_date_employee"))
                    .when(racingMapper).insertBatch(anyCollection());
            assertEquals("ALREADY_ARCHIVED", job.execute(null));
        } finally {
            org.springframework.test.util.ReflectionTestUtils.setField(job, "archiveMapper", archiveMapper);
        }
        var rows = archiveMapper.selectList();
        assertEquals(1, rows.size());
        assertEquals(second.getId(), rows.getFirst().getEmployeeId());
    }
}

package cn.iocoder.yudao.module.personnel.framework.quartz;

import cn.iocoder.yudao.framework.quartz.core.scheduler.SchedulerManager;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.quartz.CronTrigger;
import org.quartz.JobDetail;
import org.quartz.Scheduler;
import org.quartz.Trigger;
import org.quartz.TriggerKey;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.time.DateTimeException;
import java.util.TimeZone;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

class SchedulerManagerTimeZoneTest extends BaseMockitoUnitTest {

    @Mock
    private Scheduler scheduler;

    private static Constructor<SchedulerManager> twoArgConstructor() {
        try {
            return SchedulerManager.class.getConstructor(Scheduler.class, String.class);
        } catch (NoSuchMethodException ex) {
            Assumptions.abort("Requires reactor-built yudao-spring-boot-starter-job (-pl yudao-framework/yudao-spring-boot-starter-job,yudao-module-personnel)");
            throw new AssertionError(ex);
        }
    }

    @Test
    void configuredAfricaNiameyTimeZoneAppliesToAddAndUpdateTriggers() throws Exception {
        var manager = twoArgConstructor().newInstance(scheduler, "Africa/Niamey");
        manager.addJob(50102L, "personnelDailyArchiveJob", "", "0 0,30 21,22,23 * * ?", 0, 0);
        var addTrigger = ArgumentCaptor.forClass(Trigger.class);
        verify(scheduler).scheduleJob(any(JobDetail.class), addTrigger.capture());
        assertEquals(TimeZone.getTimeZone("Africa/Niamey"), ((CronTrigger) addTrigger.getValue()).getTimeZone());

        manager.updateJob("personnelDailyArchiveJob", "", "0 0,30 21,22,23 * * ?", 0, 0);
        var updateTrigger = ArgumentCaptor.forClass(Trigger.class);
        verify(scheduler).rescheduleJob(eq(new TriggerKey("personnelDailyArchiveJob")), updateTrigger.capture());
        assertEquals(TimeZone.getTimeZone("Africa/Niamey"), ((CronTrigger) updateTrigger.getValue()).getTimeZone());
    }

    @Test
    void singleArgConstructorKeepsDefaultTimeZoneCompatibility() throws Exception {
        var singleArg = new SchedulerManager(scheduler);
        singleArg.addJob(1L, "legacyJob", "", "0 0 12 * * ?", 0, 0);
        var trigger = ArgumentCaptor.forClass(Trigger.class);
        verify(scheduler).scheduleJob(any(JobDetail.class), trigger.capture());
        assertEquals(TimeZone.getDefault(), ((CronTrigger) trigger.getValue()).getTimeZone());
    }

    @Test
    void blankTimeZoneFallsBackToDefaultAndInvalidZoneIsRejected() throws Exception {
        var ctor = twoArgConstructor();
        var blankZone = ctor.newInstance(scheduler, "   ");
        blankZone.updateJob("legacyJob", "", "0 0 12 * * ?", 0, 0);
        var blankTrigger = ArgumentCaptor.forClass(Trigger.class);
        verify(scheduler).rescheduleJob(eq(new TriggerKey("legacyJob")), blankTrigger.capture());
        assertEquals(TimeZone.getDefault(), ((CronTrigger) blankTrigger.getValue()).getTimeZone());

        var ex = assertThrows(InvocationTargetException.class, () -> ctor.newInstance(scheduler, "Invalid/Zone"));
        assertInstanceOf(DateTimeException.class, ex.getCause());
    }
}

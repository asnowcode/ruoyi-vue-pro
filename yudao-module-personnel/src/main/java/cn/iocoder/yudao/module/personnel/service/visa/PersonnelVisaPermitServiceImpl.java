package cn.iocoder.yudao.module.personnel.service.visa;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.datapermission.core.annotation.DataPermission;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.personnel.controller.admin.visa.vo.PersonnelVisaPermitPageReqVO;
import cn.iocoder.yudao.module.personnel.controller.admin.visa.vo.PersonnelVisaPermitSaveReqVO;
import cn.iocoder.yudao.module.personnel.dal.dataobject.employee.PersonnelEmployeeDO;
import cn.iocoder.yudao.module.personnel.dal.dataobject.visa.PersonnelEmployeeVisaPermitDO;
import cn.iocoder.yudao.module.personnel.dal.mysql.employee.PersonnelEmployeeMapper;
import cn.iocoder.yudao.module.personnel.dal.mysql.visa.PersonnelEmployeeVisaPermitMapper;
import cn.iocoder.yudao.module.personnel.enums.EmploymentStatusEnum;
import cn.iocoder.yudao.module.personnel.enums.PermitCategoryEnum;
import cn.iocoder.yudao.module.personnel.service.security.PersonnelAccessGuard;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import cn.iocoder.yudao.module.system.api.notify.dto.NotifySendSingleToUserReqDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.personnel.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.personnel.enums.PermitProcessStatusEnum.*;

@Service
@Validated
@Slf4j
public class PersonnelVisaPermitServiceImpl implements PersonnelVisaPermitService {

    private static final ZoneId ZONE = ZoneId.of("Africa/Niamey");

    @Resource private PersonnelEmployeeVisaPermitMapper permitMapper;
    @Resource private PersonnelEmployeeMapper employeeMapper;
    @Resource private PersonnelAccessGuard accessGuard;
    @Resource private AdminUserApi adminUserApi;
    @Resource private PermissionCommonApi permissionApi;
    @Resource private NotifyMessageSendApi notifyMessageSendApi;
    @Resource private PlatformTransactionManager transactionManager;

    @Override
    @Transactional(rollbackFor = Exception.class)
    @DataPermission(enable = false)
    public Long createVisaPermit(PersonnelVisaPermitSaveReqVO reqVO) {
        PersonnelEmployeeDO employee = accessGuard.assertCanEditVisaPermit(reqVO.getEmployeeId());
        PersonnelEmployeeVisaPermitDO permit = BeanUtils.toBean(reqVO, PersonnelEmployeeVisaPermitDO.class);
        permit.setId(null);
        permit.setPassportNoSnapshot(employee.getPassportNo());
        assertNoOtherCurrent(permit);
        if (Boolean.TRUE.equals(permit.getIsCurrent())) {
            permit.setProcessStatus(status(permit.getExpiryDate(), LocalDate.now(ZONE)));
            assertAlertEligible(permit);
        }
        permitMapper.insert(permit);
        return permit.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @DataPermission(enable = false)
    public void updateVisaPermit(PersonnelVisaPermitSaveReqVO reqVO) {
        PersonnelEmployeeVisaPermitDO old = loadForWrite(reqVO.getId());
        if (!Objects.equals(old.getEmployeeId(), reqVO.getEmployeeId())) {
            throw exception(VISA_PERMIT_EMPLOYEE_IMMUTABLE);
        }
        PersonnelEmployeeVisaPermitDO update = BeanUtils.toBean(reqVO, PersonnelEmployeeVisaPermitDO.class);
        update.setIsCurrent(old.getIsCurrent());
        assertNoOtherCurrent(update);
        if (Boolean.TRUE.equals(update.getIsCurrent())) {
            assertAlertEligible(update);
        }
        boolean resetAlert = !Objects.equals(old.getExpiryDate(), update.getExpiryDate());
        if ((resetAlert || Boolean.TRUE.equals(update.getIsCurrent()))
                && DATE_DRIVEN_STATUSES.contains(update.getProcessStatus())) {
            update.setProcessStatus(status(update.getExpiryDate(), LocalDate.now(ZONE)));
        }
        permitMapper.update(update, Wrappers.<PersonnelEmployeeVisaPermitDO>lambdaUpdate()
                .eq(PersonnelEmployeeVisaPermitDO::getId, old.getId())
                .set(update.getPermitSubType() == null, PersonnelEmployeeVisaPermitDO::getPermitSubType, null)
                .set(update.getPermitNo() == null, PersonnelEmployeeVisaPermitDO::getPermitNo, null)
                .set(update.getIssuingAuthority() == null, PersonnelEmployeeVisaPermitDO::getIssuingAuthority, null)
                .set(update.getApplicationDate() == null, PersonnelEmployeeVisaPermitDO::getApplicationDate, null)
                .set(update.getIssueDate() == null, PersonnelEmployeeVisaPermitDO::getIssueDate, null)
                .set(update.getEffectiveDate() == null, PersonnelEmployeeVisaPermitDO::getEffectiveDate, null)
                .set(update.getExpiryDate() == null, PersonnelEmployeeVisaPermitDO::getExpiryDate, null)
                .set(update.getEntryType() == null, PersonnelEmployeeVisaPermitDO::getEntryType, null)
                .set(update.getMaxStayDays() == null, PersonnelEmployeeVisaPermitDO::getMaxStayDays, null)
                .set(update.getAttachmentUrl() == null, PersonnelEmployeeVisaPermitDO::getAttachmentUrl, null)
                .set(update.getRemarks() == null, PersonnelEmployeeVisaPermitDO::getRemarks, null)
                .set(resetAlert, PersonnelEmployeeVisaPermitDO::getLastAlertThreshold, null));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @DataPermission(enable = false)
    public void promoteVisaPermit(Long id) {
        PersonnelEmployeeVisaPermitDO permit = loadForWrite(id);
        assertAlertEligible(permit);
        permitMapper.update(new PersonnelEmployeeVisaPermitDO(), Wrappers.<PersonnelEmployeeVisaPermitDO>lambdaUpdate()
                .eq(PersonnelEmployeeVisaPermitDO::getEmployeeId, permit.getEmployeeId())
                .eq(PersonnelEmployeeVisaPermitDO::getPermitCategory, permit.getPermitCategory())
                .eq(PersonnelEmployeeVisaPermitDO::getIsCurrent, true)
                .set(PersonnelEmployeeVisaPermitDO::getIsCurrent, false));
        permitMapper.update(new PersonnelEmployeeVisaPermitDO(), Wrappers.<PersonnelEmployeeVisaPermitDO>lambdaUpdate()
                .eq(PersonnelEmployeeVisaPermitDO::getId, id)
                .set(PersonnelEmployeeVisaPermitDO::getIsCurrent, true)
                .set(PersonnelEmployeeVisaPermitDO::getProcessStatus, status(permit.getExpiryDate(), LocalDate.now(ZONE)))
                .set(PersonnelEmployeeVisaPermitDO::getLastAlertThreshold, null));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @DataPermission(enable = false)
    public void deleteVisaPermit(Long id) {
        loadForWrite(id);
        permitMapper.deleteById(id);
    }

    private PersonnelEmployeeVisaPermitDO loadForWrite(Long id) {
        PersonnelEmployeeVisaPermitDO permit = id == null ? null : permitMapper.selectById(id);
        if (permit == null) {
            throw exception(VISA_PERMIT_NOT_EXISTS);
        }
        // All visa mutations serialize on the parent, including the first permit in a category.
        accessGuard.assertCanEditVisaPermit(permit.getEmployeeId());
        permit = permitMapper.selectById(id);
        if (permit == null) {
            throw exception(VISA_PERMIT_NOT_EXISTS);
        }
        return permit;
    }

    private void assertNoOtherCurrent(PersonnelEmployeeVisaPermitDO permit) {
        if (!Boolean.TRUE.equals(permit.getIsCurrent())) {
            return;
        }
        PersonnelEmployeeVisaPermitDO current = permitMapper.selectCurrentByEmployeeIdAndCategory(
                permit.getEmployeeId(), permit.getPermitCategory());
        if (current != null && !Objects.equals(current.getId(), permit.getId())) {
            throw exception(VISA_PERMIT_CURRENT_DUPLICATE);
        }
    }

    @Override
    public List<PersonnelEmployeeVisaPermitDO> getVisaPermitListByEmployee(Long employeeId) {
        return permitMapper.selectList(new LambdaQueryWrapperX<PersonnelEmployeeVisaPermitDO>()
                .eq(PersonnelEmployeeVisaPermitDO::getEmployeeId, employeeId)
                .orderByDesc(PersonnelEmployeeVisaPermitDO::getId));
    }

    @Override
    public PageResult<PersonnelEmployeeVisaPermitDO> getVisaPermitPage(PersonnelVisaPermitPageReqVO reqVO) {
        return permitMapper.selectPage(reqVO);
    }

    @Override
    @DataPermission(enable = false)
    public ExpiryAlertResult scanAndNotifyExpiringPermits() {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        LocalDate today = LocalDate.now(ZONE);
        Map<Long, PersonnelEmployeeDO> employees = employeeMapper.selectList(new LambdaQueryWrapperX<PersonnelEmployeeDO>()
                        .eq(PersonnelEmployeeDO::getTenantId, tenantId)
                        .eq(PersonnelEmployeeDO::getEmploymentStatus, EmploymentStatusEnum.ACTIVE.getStatus()))
                .stream().collect(Collectors.toMap(PersonnelEmployeeDO::getId, Function.identity()));
        if (employees.isEmpty()) {
            return new ExpiryAlertResult(0, 0, 0, 0, adminUserApi.getActiveUserIdsByRoleCode("personnel_hr").isEmpty());
        }
        List<PersonnelEmployeeVisaPermitDO> permits = permitMapper.selectList(new LambdaQueryWrapperX<PersonnelEmployeeVisaPermitDO>()
                .eq(PersonnelEmployeeVisaPermitDO::getTenantId, tenantId)
                .in(PersonnelEmployeeVisaPermitDO::getEmployeeId, employees.keySet())
                .eq(PersonnelEmployeeVisaPermitDO::getIsCurrent, true));
        int refreshed = 0;
        for (PersonnelEmployeeVisaPermitDO permit : permits) {
            // APPLYING and CANCELLED are set by people, not by dates, so Pass 1 never overrides them.
            if (permit.getExpiryDate() == null || !DATE_DRIVEN_STATUSES.contains(permit.getProcessStatus())) {
                continue;
            }
            String status = status(permit.getExpiryDate(), today);
            if (!status.equals(permit.getProcessStatus())) {
                refreshed += permitMapper.update(null, Wrappers.<PersonnelEmployeeVisaPermitDO>lambdaUpdate()
                        .eq(PersonnelEmployeeVisaPermitDO::getId, permit.getId())
                        .eq(PersonnelEmployeeVisaPermitDO::getExpiryDate, permit.getExpiryDate())
                        .eq(PersonnelEmployeeVisaPermitDO::getProcessStatus, permit.getProcessStatus())
                        .eq(PersonnelEmployeeVisaPermitDO::getIsCurrent, true)
                        .set(PersonnelEmployeeVisaPermitDO::getProcessStatus, status));
            }
        }
        Set<Long> hrIds = adminUserApi.getActiveUserIdsByRoleCode("personnel_hr");
        Map<Long, DeptDataPermissionRespDTO> hrScopes = new LinkedHashMap<>();
        for (Long hrId : hrIds) {
            try {
                hrScopes.put(hrId, permissionApi.getDeptDataPermission(hrId));
            } catch (Exception ex) {
                log.warn("[scanAndNotifyExpiringPermits][hrUserId={} scope lookup failed, skipped]", hrId, ex);
            }
        }
        int sentOk = 0;
        int failed = 0;
        int alerts = 0;
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        for (PersonnelEmployeeVisaPermitDO permit : permits) {
            try {
                ExpiryAlertResult result = transaction.execute(ignored -> notifyExpiringPermit(
                        permit.getId(), hrScopes, today));
                sentOk += result.sentOk();
                failed += result.failed();
                alerts += result.alerts();
            } catch (Exception ex) {
                failed++;
                log.warn("[scanAndNotifyExpiringPermits][permitId={} transaction failed]", permit.getId(), ex);
            }
        }
        return new ExpiryAlertResult(refreshed, sentOk, failed, alerts, hrScopes.isEmpty());
    }

    private ExpiryAlertResult notifyExpiringPermit(Long permitId,
                                                  Map<Long, DeptDataPermissionRespDTO> hrScopes, LocalDate today) {
        // Hold the row lock through sending so overlapping scans recheck the committed threshold.
        PersonnelEmployeeVisaPermitDO permit = permitMapper.selectOne(new LambdaQueryWrapperX<PersonnelEmployeeVisaPermitDO>()
                .eq(PersonnelEmployeeVisaPermitDO::getId, permitId)
                .eq(PersonnelEmployeeVisaPermitDO::getIsCurrent, true)
                .last("FOR UPDATE"));
        if (permit == null || permit.getExpiryDate() == null || !DATE_DRIVEN_STATUSES.contains(permit.getProcessStatus())) {
            return new ExpiryAlertResult(0, 0, 0, 0, hrScopes.isEmpty());
        }
        PersonnelEmployeeDO employee = employeeMapper.selectById(permit.getEmployeeId());
        if (employee == null || !EmploymentStatusEnum.ACTIVE.getStatus().equals(employee.getEmploymentStatus())) {
            return new ExpiryAlertResult(0, 0, 0, 0, hrScopes.isEmpty());
        }
        long days = ChronoUnit.DAYS.between(today, permit.getExpiryDate());
        Integer threshold = threshold(days);
        if (threshold == null || permit.getLastAlertThreshold() != null && threshold >= permit.getLastAlertThreshold()) {
            return new ExpiryAlertResult(0, 0, 0, 0, hrScopes.isEmpty());
        }
        int sentOk = 0;
        int failed = 0;
        Set<Long> recipients = new LinkedHashSet<>();
        hrScopes.forEach((userId, scope) -> {
            if (scope != null && (Boolean.TRUE.equals(scope.getAll()) || scope.getDeptIds().contains(employee.getDeptId()))) {
                recipients.add(userId);
            }
        });
        if (employee.getSiteManagerUserId() != null) {
            try {
                AdminUserRespDTO manager = adminUserApi.getUser(employee.getSiteManagerUserId());
                if (manager != null && CommonStatusEnum.ENABLE.getStatus().equals(manager.getStatus())) {
                    recipients.add(manager.getId());
                }
            } catch (Exception ex) {
                failed++;
                log.warn("[scanAndNotifyExpiringPermits][permitId={} managerId={} lookup failed]",
                        permit.getId(), employee.getSiteManagerUserId(), ex);
            }
        }
        for (Long userId : recipients) {
            try {
                NotifySendSingleToUserReqDTO message = new NotifySendSingleToUserReqDTO();
                message.setUserId(userId);
                message.setTemplateCode("personnel_visa_expiry_alert");
                message.setTemplateParams(Map.of(
                        "employeeName", StrUtil.blankToDefault(employee.getChineseName(), StrUtil.nullToEmpty(employee.getEnglishName())),
                        "permitCategory", PermitCategoryEnum.valueOf(permit.getPermitCategory()).getName(),
                        "permitNo", StrUtil.nullToEmpty(permit.getPermitNo()),
                        "expiryDate", permit.getExpiryDate().toString(),
                        "daysRemaining", days));
                // A disabled template returns null without sending a message.
                if (notifyMessageSendApi.sendSingleMessageToAdmin(message) != null) {
                    sentOk++;
                } else {
                    failed++;
                }
            } catch (Exception ex) {
                failed++;
                log.warn("[scanAndNotifyExpiringPermits][permitId={} userId={} send failed]", permit.getId(), userId, ex);
            }
        }
        if (sentOk > 0) {
            permitMapper.update(null, Wrappers.<PersonnelEmployeeVisaPermitDO>lambdaUpdate()
                    .eq(PersonnelEmployeeVisaPermitDO::getId, permit.getId())
                    .set(PersonnelEmployeeVisaPermitDO::getLastAlertThreshold, threshold));
        }
        return new ExpiryAlertResult(0, sentOk, failed, sentOk > 0 ? 1 : 0, hrScopes.isEmpty());
    }

    private static final List<String> DATE_DRIVEN_STATUSES =
            List.of(VALID.getStatus(), EXPIRING.getStatus(), EXPIRED.getStatus());

    private static void assertAlertEligible(PersonnelEmployeeVisaPermitDO permit) {
        if (permit.getExpiryDate() == null || !DATE_DRIVEN_STATUSES.contains(permit.getProcessStatus())) {
            throw exception(VISA_PERMIT_CURRENT_INVALID);
        }
    }

    private static String status(LocalDate expiryDate, LocalDate today) {
        if (expiryDate == null) {
            return VALID.getStatus();
        }
        long days = ChronoUnit.DAYS.between(today, expiryDate);
        return days < 0 ? EXPIRED.getStatus() : days <= 30 ? EXPIRING.getStatus() : VALID.getStatus();
    }

    private static Integer threshold(long days) {
        if (days <= 0) {
            return 0;
        }
        for (int threshold : new int[]{7, 15, 30, 60}) {
            if (days <= threshold) {
                return threshold;
            }
        }
        return null;
    }
}

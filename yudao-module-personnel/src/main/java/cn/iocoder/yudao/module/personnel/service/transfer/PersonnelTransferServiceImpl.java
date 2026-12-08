package cn.iocoder.yudao.module.personnel.service.transfer;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.personnel.controller.admin.transfer.vo.*;
import cn.iocoder.yudao.module.personnel.dal.dataobject.employee.PersonnelEmployeeDO;
import cn.iocoder.yudao.module.personnel.dal.dataobject.transfer.PersonnelTransferDO;
import cn.iocoder.yudao.module.personnel.dal.mysql.employee.PersonnelEmployeeMapper;
import cn.iocoder.yudao.module.personnel.dal.mysql.transfer.PersonnelTransferMapper;
import cn.iocoder.yudao.module.personnel.service.security.PersonnelAccessGuard;
import cn.iocoder.yudao.module.personnel.service.security.PersonnelScopeResolver;
import cn.iocoder.yudao.module.personnel.service.topology.PersonnelDictTopologyService;
import cn.iocoder.yudao.module.personnel.util.PersonnelClock;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import cn.iocoder.yudao.module.system.api.notify.dto.NotifySendSingleToUserReqDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.mzt.logapi.context.LogRecordContext;
import com.mzt.logapi.starter.annotation.LogRecord;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import java.util.*;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.personnel.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.personnel.enums.LogRecordConstants.*;

@Service
@Validated
@Slf4j
public class PersonnelTransferServiceImpl implements PersonnelTransferService {
    @Resource private PersonnelEmployeeMapper employeeMapper;
    @Resource private PersonnelTransferMapper transferMapper;
    @Resource private PersonnelAccessGuard accessGuard;
    @Resource private PersonnelScopeResolver scopeResolver;
    @Resource private PersonnelDictTopologyService topologyService;
    @Resource private PersonnelClock clock;
    @Resource private AdminUserApi adminUserApi;
    @Resource private NotifyMessageSendApi notifyMessageSendApi;

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = PERSONNEL_TRANSFER_TYPE, subType = PERSONNEL_TRANSFER_CREATE_SUB_TYPE,
            bizNo = "0", success = PERSONNEL_TRANSFER_CREATE_SUCCESS)
    public String createBatchTransfer(PersonnelTransferCreateReqVO req) {
        accessGuard.assertPermission("personnel:transfer:create");
        return DataPermissionUtils.executeIgnore(() -> {
            topologyService.validateAreaLocation(req.getTargetArea(), req.getTargetWorkLocation());
            String targetPlant = topologyService.derivePlant(req.getTargetArea());
            var ids = req.getEmployeeIds().stream().distinct().toList();
            var employees = employeeMapper.selectListForUpdate(new LambdaQueryWrapper<PersonnelEmployeeDO>()
                    .in(PersonnelEmployeeDO::getId, ids).orderByAsc(PersonnelEmployeeDO::getId));
            if (employees.size() != ids.size()) {
                throw exception(EMPLOYEE_NOT_EXISTS);
            }
            for (var employee : employees) {
                accessGuard.assertCanInitiateTransfer(employee.getDeptId(), employee.getPlant(), employee.getArea(), employee.getPersonnelType());
                if (!"ACTIVE".equals(employee.getEmploymentStatus())) {
                    throw exception(TRANSFER_EMPLOYEE_NOT_ACTIVE);
                }
            }
            if (!transferMapper.selectActivePendingEmployeeIds(ids).isEmpty()) {
                throw exception(TRANSFER_ACTIVE_DUPLICATE);
            }
            String batchNo = IdUtil.fastSimpleUUID();
            var now = clock.now();
            for (var employee : employees) {
                var transfer = new PersonnelTransferDO();
                transfer.setBatchNo(batchNo);
                transfer.setEmployeeId(employee.getId());
                transfer.setEmployeeNo(employee.getEmployeeNo());
                transfer.setEmployeeName(StrUtil.blankToDefault(employee.getChineseName(), employee.getEnglishName()));
                transfer.setSourceArea(employee.getArea());
                transfer.setSourcePlant(employee.getPlant());
                transfer.setSourceWorkLocation(employee.getWorkLocation());
                transfer.setTargetArea(req.getTargetArea());
                transfer.setTargetPlant(targetPlant);
                transfer.setTargetWorkLocation(req.getTargetWorkLocation());
                transfer.setReason(req.getReason());
                transfer.setStatus("PENDING");
                transfer.setInitiatorUserId(SecurityFrameworkUtils.getLoginUserId());
                transfer.setCreateTime(now);
                try {
                    transferMapper.insert(transfer);
                } catch (DuplicateKeyException ex) {
                    throw exception(TRANSFER_ACTIVE_DUPLICATE);
                }
            }
            LogRecordContext.putVariable("batchNo", batchNo);
            return batchNo;
        });
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = PERSONNEL_TRANSFER_TYPE, subType = PERSONNEL_TRANSFER_ACCEPT_SUB_TYPE,
            bizNo = "{{#req.ids[0]}}", success = "接收动迁 {{#req.ids}}")
    public void acceptTransfer(PersonnelTransferActionReqVO req) {
        accessGuard.assertPermission("personnel:transfer:accept");
        handleTransfers(req.getIds(), "ACCEPTED", null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = PERSONNEL_TRANSFER_TYPE, subType = PERSONNEL_TRANSFER_REJECT_SUB_TYPE,
            bizNo = "{{#req.id}}", success = "驳回动迁 {{#req.id}}，原因：{{#req.rejectReason}}")
    public void rejectTransfer(PersonnelTransferRejectReqVO req) {
        accessGuard.assertPermission("personnel:transfer:reject");
        handleTransfers(List.of(req.getId()), "REJECTED", req.getRejectReason());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = PERSONNEL_TRANSFER_TYPE, subType = PERSONNEL_TRANSFER_CANCEL_SUB_TYPE,
            bizNo = "{{#id}}", success = PERSONNEL_TRANSFER_CANCEL_SUCCESS)
    public void cancelTransfer(Long id) {
        accessGuard.assertPermission("personnel:transfer:cancel");
        handleTransfers(List.of(id), "CANCELLED", "发起人撤回 / Cancelled by initiator");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = PERSONNEL_TRANSFER_TYPE, subType = PERSONNEL_TRANSFER_FORCE_CANCEL_SUB_TYPE,
            bizNo = "{{#req.id}}", success = "强制取消动迁 {{#req.id}}，原因：{{#req.rejectReason}}")
    public void forceCancelTransfer(PersonnelTransferRejectReqVO req) {
        accessGuard.assertPermission("personnel:transfer:force-cancel");
        accessGuard.assertCanForceCancel();
        handleTransfers(List.of(req.getId()), "FORCE_CANCELLED", req.getRejectReason());
    }

    private void handleTransfers(List<Long> requestedIds, String action, String reason) {
        DataPermissionUtils.executeIgnore(() -> {
            var ids = requestedIds.stream().distinct().toList();
            var references = transferMapper.selectList(new LambdaQueryWrapper<PersonnelTransferDO>()
                    .select(PersonnelTransferDO::getId, PersonnelTransferDO::getEmployeeId).in(PersonnelTransferDO::getId, ids));
            if (references.size() != ids.size()) {
                throw exception(TRANSFER_NOT_EXISTS);
            }
            var employeeIds = references.stream().map(PersonnelTransferDO::getEmployeeId).distinct().toList();
            var employees = employeeMapper.selectListForUpdate(new LambdaQueryWrapper<PersonnelEmployeeDO>()
                    .in(PersonnelEmployeeDO::getId, employeeIds).orderByAsc(PersonnelEmployeeDO::getId)).stream()
                    .collect(Collectors.toMap(PersonnelEmployeeDO::getId, employee -> employee));
            // Read the full rows after employee locks so a concurrent handler's committed status is visible.
            var transfers = transferMapper.selectList(new LambdaQueryWrapper<PersonnelTransferDO>()
                    .in(PersonnelTransferDO::getId, ids).orderByAsc(PersonnelTransferDO::getEmployeeId));
            for (var transfer : transfers) {
                var employee = employees.get(transfer.getEmployeeId());
                if (employee == null) {
                    throw exception(EMPLOYEE_NOT_EXISTS);
                }
                if ("ACCEPTED".equals(action) || "REJECTED".equals(action)) {
                    accessGuard.assertCanHandleTransfer(employee.getDeptId(), transfer.getTargetPlant(), transfer.getTargetArea(), employee.getPersonnelType());
                } else if ("CANCELLED".equals(action)) {
                    accessGuard.assertCanInitiateTransfer(employee.getDeptId(), transfer.getSourcePlant(), transfer.getSourceArea(), employee.getPersonnelType());
                    if (!Objects.equals(transfer.getInitiatorUserId(), SecurityFrameworkUtils.getLoginUserId())) {
                        throw exception(TRANSFER_ACCESS_DENIED);
                    }
                }
                if (!"PENDING".equals(transfer.getStatus())) {
                    throw exception(TRANSFER_NOT_PENDING);
                }
                if ("ACCEPTED".equals(action)) {
                    if (!Objects.equals(employee.getArea(), transfer.getSourceArea())) {
                        throw exception(TRANSFER_SOURCE_AREA_MISMATCH);
                    }
                    if (!"ACTIVE".equals(employee.getEmploymentStatus())) {
                        throw exception(TRANSFER_EMPLOYEE_NOT_ACTIVE);
                    }
                    topologyService.validateAreaLocation(transfer.getTargetArea(), transfer.getTargetWorkLocation());
                    employeeMapper.update(new PersonnelEmployeeDO(), new LambdaUpdateWrapper<PersonnelEmployeeDO>()
                            .eq(PersonnelEmployeeDO::getId, employee.getId())
                            .set(PersonnelEmployeeDO::getArea, transfer.getTargetArea())
                            .set(PersonnelEmployeeDO::getWorkLocation, transfer.getTargetWorkLocation())
                            .set(PersonnelEmployeeDO::getPlant, topologyService.derivePlant(transfer.getTargetArea())));
                }
                var update = new PersonnelTransferDO();
                update.setId(transfer.getId());
                update.setStatus("FORCE_CANCELLED".equals(action) ? "CANCELLED" : action);
                update.setReceiverUserId(SecurityFrameworkUtils.getLoginUserId());
                update.setHandledAt(clock.now());
                update.setRejectReason(reason);
                if (transferMapper.updateStatusFromPending(update) != 1) {
                    throw exception(TRANSFER_NOT_PENDING);
                }
                notifyTransfer(transfer, action, reason);
            }
        });
    }

    private void notifyTransfer(PersonnelTransferDO transfer, String action, String reason) {
        // 只有 Accept/Reject 有对应站内信模板；撤回与强制取消不得套用“被拒绝”文案谎报结果
        if (!"ACCEPTED".equals(action) && !"REJECTED".equals(action)) {
            return;
        }
        var recipients = new LinkedHashSet<Long>();
        recipients.add(transfer.getInitiatorUserId());
        for (String area : new LinkedHashSet<>(List.of(transfer.getSourceArea(), transfer.getTargetArea()))) {
            var chiefs = adminUserApi.getActiveUserIdsByRoleCode("personnel_area_chief_" + area.toLowerCase(Locale.ROOT));
            if (chiefs.isEmpty()) {
                log.warn("No active personnel area chief: area={}, transferId={}", area, transfer.getId());
            }
            recipients.addAll(chiefs);
        }
        boolean accepted = "ACCEPTED".equals(action);
        Map<String, Object> params = new HashMap<>();
        params.put("employeeName", transfer.getEmployeeName());
        params.put("employeeNo", transfer.getEmployeeNo());
        params.put("sourceArea", transfer.getSourceArea());
        params.put("targetArea", transfer.getTargetArea());
        params.put("targetWorkLocation", transfer.getTargetWorkLocation());
        params.put("reason", transfer.getReason());
        params.put("rejectReason", reason);
        for (Long recipient : recipients) {
            notifyMessageSendApi.sendSingleMessageToAdmin(new NotifySendSingleToUserReqDTO().setUserId(recipient)
                    .setTemplateCode(accepted ? "personnel_transfer_accepted" : "personnel_transfer_rejected").setTemplateParams(params));
        }
    }

    @Override
    public PageResult<PersonnelTransferRespVO> getTransferPage(PersonnelTransferPageReqVO req) {
        var scope = scopeResolver.resolve();
        var visibleIds = "TIMELINE".equals(req.getTab())
                ? employeeMapper.selectList(new LambdaQueryWrapper<PersonnelEmployeeDO>().select(PersonnelEmployeeDO::getId))
                    .stream().map(PersonnelEmployeeDO::getId).toList() : List.<Long>of();
        var page = transferMapper.selectTransferPage(req, req.getTab(), req.getStatus(), req.getArea(),
                SecurityFrameworkUtils.getLoginUserId(), scope, visibleIds);
        var rows = BeanUtils.toBean(page.getList(), PersonnelTransferRespVO.class);
        var cutoff = clock.now().minusHours(48);
        rows.forEach(row -> row.setIsOverdue48h("PENDING".equals(row.getStatus()) && row.getCreateTime().isBefore(cutoff)));
        return new PageResult<>(rows, page.getTotal());
    }
}

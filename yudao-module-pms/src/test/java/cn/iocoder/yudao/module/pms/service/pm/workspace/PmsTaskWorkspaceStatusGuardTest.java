package cn.iocoder.yudao.module.pms.service.pm.workspace;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.pms.controller.admin.pm.workitem.vo.status.PmsWorkItemStatusUpdateReqVO;
import cn.iocoder.yudao.module.pms.dal.dataobject.pm.workitem.PmsWorkItemDO;
import cn.iocoder.yudao.module.pms.dal.dataobject.pm.workitem.PmsWorkItemStatusDO;
import cn.iocoder.yudao.module.pms.dal.mysql.pm.workitem.PmsWorkItemMapper;
import cn.iocoder.yudao.module.pms.enums.pm.workitem.PmsTaskWorkspaceStatusEnum;
import cn.iocoder.yudao.module.pms.service.pm.workitem.PmsWorkItemServiceImpl;
import cn.iocoder.yudao.module.pms.service.pm.workitem.PmsWorkItemStatusService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import static cn.iocoder.yudao.module.pms.enums.ErrorCodeConstants.WORKSPACE_INVALID_STATE;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PmsTaskWorkspaceStatusGuardTest {
    @Test void legacyStatusUpdateRejectsEveryWorkspaceState() {
        PmsWorkItemMapper mapper = mock(PmsWorkItemMapper.class);
        PmsWorkItemStatusService statuses = mock(PmsWorkItemStatusService.class);
        PmsWorkItemServiceImpl service = new PmsWorkItemServiceImpl();
        ReflectionTestUtils.setField(service, "workItemMapper", mapper);
        ReflectionTestUtils.setField(service, "workItemStatusService", statuses);
        when(mapper.selectById(1L)).thenReturn(new PmsWorkItemDO().setId(1L).setStatusId(10L));
        PmsWorkItemStatusUpdateReqVO req = new PmsWorkItemStatusUpdateReqVO(); req.setId(1L); req.setStatusId(11L);
        for (PmsTaskWorkspaceStatusEnum s : PmsTaskWorkspaceStatusEnum.values()) {
            when(statuses.getWorkItemStatus(10L)).thenReturn(new PmsWorkItemStatusDO().setId(10L).setSystemCode(s.getSystemCode()));
            ServiceException e = assertThrows(ServiceException.class, () -> service.updateWorkItemStatus(req, 1L));
            assertEquals(WORKSPACE_INVALID_STATE.getCode(), e.getCode());
        }
        verify(mapper, never()).updateStatusAndSortById(any(), any(), any(), any());
    }
}

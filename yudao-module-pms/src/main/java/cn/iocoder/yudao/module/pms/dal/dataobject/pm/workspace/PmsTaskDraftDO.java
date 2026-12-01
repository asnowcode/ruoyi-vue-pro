package cn.iocoder.yudao.module.pms.dal.dataobject.pm.workspace;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import lombok.EqualsAndHashCode;

@TableName("pms_task_draft")
@KeySequence("pms_task_draft_seq")
@Data
@EqualsAndHashCode(callSuper = true)
public class PmsTaskDraftDO extends BaseDO {
    @TableId
    private Long id;
    private Long projectId;
    private Long userId;
    private String payload;
}

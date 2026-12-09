package cn.iocoder.yudao.module.personnel.dal.dataobject.topology;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@TableName("personnel_position_section")
@Data
@EqualsAndHashCode(callSuper = true)
public class PersonnelPositionSectionDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 所属业务部门 ID（如生产部 101） */
    private Long deptId;

    /** 标准岗位名称（驼峰/首字母大写，去除首尾空格） */
    private String positionName;

    /** 路英文简写 Enum（如 MNG / OPS / MAINT / PWR / ENG / PROD_SUPPORT / PROD / VENDOR_TECH / TRN） */
    private String sectionCode;

    /** 路中文名称 */
    private String sectionName;

    /** 对应的 system_dept.id */
    private Long sectionDeptId;

    /** 排序 */
    private Integer sort;

    /** 状态（0 正常 1 停用） */
    private Integer status;

    /** 备注 */
    private String remark;
}

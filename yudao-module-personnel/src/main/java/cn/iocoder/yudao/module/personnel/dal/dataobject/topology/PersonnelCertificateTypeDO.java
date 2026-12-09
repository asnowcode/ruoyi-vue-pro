package cn.iocoder.yudao.module.personnel.dal.dataobject.topology;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@TableName("personnel_certificate_type")
@Data
@EqualsAndHashCode(callSuper = true)
public class PersonnelCertificateTypeDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 证件编码（大写枚举，如 ELECTRICIAN / AGT / H2S / NONE） */
    private String code;

    /** 证件中文名称（界面与导入展示名） */
    private String name;

    /** 证件英文名称 */
    private String englishName;

    /** 排序 */
    private Integer sort;

    /** 状态（0 正常 1 停用） */
    private Integer status;

    /** 备注 */
    private String remark;
}

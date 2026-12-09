package cn.iocoder.yudao.module.personnel.controller.admin.topology.vo;

public record PersonnelPositionTopologyRespVO(Long deptId, String positionName, Long defaultSectionDeptId,
                                              java.util.List<Long> allowedSectionDeptIds,
                                              String sectionCode, String sectionName) { }

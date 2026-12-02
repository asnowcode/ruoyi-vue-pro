package cn.iocoder.yudao.module.pms.controller.admin.pm.workspace.vo;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.Data;
import tools.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;

/** JSON contract shared with src/api/task/types.ts. Dates are ISO strings, never epoch numbers. */
public final class PmsTaskWorkspaceVO {
    private PmsTaskWorkspaceVO() {}

    public record User(Long id, String nickname, String avatar, Long deptId, Long managerId) {}
    public record Member(@NotNull Long userId, @NotNull @Min(1) @Max(4) Integer level) {}
    @Data
    public static class ProjectSave {
        private Long id;
        @NotBlank @Size(max = 50) private String name;
        private String description = "";
        private String icon;
        private String color;
        private Long deptId;
        @NotNull private Long leadId;
        private String startDate;
        private String dueDate;
        private String status;
        @Valid private List<Member> initialMembers = List.of();
    }
    public record MembersSave(@NotNull Long projectId, @NotNull @Valid List<Member> members) {}
    public record Project(Long id, String code, String name, String description, String status, String icon,
                          String color, Long deptId, String deptName, Long ownerId, Long leadId,
                          String startDate, String dueDate, List<Member> members, boolean pinned, String lastActivityAt) {}
    public record ProjectDetail(Project project, List<Task> tasks) {}
    @Data
    public static class TaskCreate {
        @NotNull private Long projectId;
        @NotBlank @Size(max = 100) private String title;
        private String description = "";
        @NotNull private String priority;
        private Long assigneeId;
        @NotNull private String status;
        private String startDate;
        private String dueDate;
        @NotNull private List<Long> labelIds = List.of();
        @NotNull private List<JsonNode> subtasks = List.of();
        @NotNull private List<String> fileUrls = List.of();
    }
    public record SubtaskCreate(@NotNull Long parentId, @NotBlank @Size(max = 100) String title,
                                @NotNull Long assigneeId, Boolean isMilestone, Boolean requiresApprovalFlag) {}
    public record Ancestor(Long id, String code, String title, Long assigneeId) {}
    public record Task(Long id, Long projectId, Long parentId, String code, String title, String description,
                       String status, String priority, Long creatorId, Long assigneeId, String acceptedAt,
                       String startDate, String dueDate, String completedAt, int progress, int returnCount,
                       String returnReason, List<Long> labelIds, List<String> fileUrls, List<Long> collaboratorIds,
                       String actualStartTime, boolean isMilestone, boolean requiresApprovalFlag,
                       Long archivedOwnerId, int subtaskTotal, int subtaskDone, String updatedAt,
                       List<Ancestor> ancestors) {}
    public record TaskCreated(Task task, List<Task> subtasks) {}
    @Data
    public static class TaskQuery {
        private Long projectId;
        private Long assigneeId;
        private Long creatorId;
        private String status;
        private String keyword;
        private Boolean topOnly;
    }
    public record Transition(@NotNull Long id, @NotBlank String action, JsonNode payload) {}
    public record Toggle(@NotNull Long id, @NotNull Boolean done) {}
    public record RemoveFile(@NotNull Long taskId, @NotBlank String url) {}
    public record CommentCreate(@NotNull Long taskId, Long parentId, @NotBlank String content) {}
    public record Comment(Long id, Long taskId, Long parentId, Long userId, String content, String createdAt) {}
    public record Activity(Long id, Long projectId, Long taskId, String taskCode, String taskTitle,
                           Long actorId, String actionCode, Map<String, Object> actionParams, String createdAt) {}
    public record ProjectFile(Long id, String url, String name, String type, Long size, Long creatorId,
                              String createTime, Long taskId, String taskCode, String taskTitle) {}
    public record Label(Long id, String name, String color) {}
}

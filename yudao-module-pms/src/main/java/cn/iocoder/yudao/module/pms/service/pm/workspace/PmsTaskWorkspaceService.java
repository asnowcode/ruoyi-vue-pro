package cn.iocoder.yudao.module.pms.service.pm.workspace;

import cn.iocoder.yudao.module.pms.controller.admin.pm.workspace.vo.PmsTaskWorkspaceVO.*;
import tools.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;

public interface PmsTaskWorkspaceService {
    List<User> listUsers();
    List<Project> listProjects(String keyword, String status);
    ProjectDetail getProjectDetail(Long id);
    Project createProject(ProjectSave req);
    Project updateProject(ProjectSave req);
    Project toggleProjectPin(Long id);
    Project saveProjectMembers(MembersSave req);
    List<Task> getTaskList(TaskQuery query);
    TaskCreated createTask(TaskCreate req);
    Task updateTask(JsonNode req);
    void recycleTask(Long id);
    Task createSubtask(SubtaskCreate req);
    void deleteSubtask(Long id);
    Task toggleSubtask(Toggle req);
    Task transitionTask(Transition req);
    List<Comment> listComments(Long taskId);
    Comment createComment(CommentCreate req);
    List<ProjectFile> listProjectFiles(Long projectId);
    Task removeTaskFile(RemoveFile req);
    List<Activity> listActivities(Long projectId, Long taskId);
    List<Map<String, Object>> listTaskDrafts(Long projectId);
    Map<String, Object> saveTaskDraft(JsonNode req);
    void deleteTaskDraft(Long id);
    List<Label> listLabels();
}

package cn.iocoder.yudao.module.pms.controller.admin.pm.workspace;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.pms.controller.admin.pm.workspace.vo.PmsTaskWorkspaceVO.*;
import cn.iocoder.yudao.module.pms.service.pm.workspace.PmsTaskWorkspaceService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@RestController
@RequestMapping("/pms/task-workspace")
@Validated
public class PmsTaskWorkspaceController {
    @Resource private PmsTaskWorkspaceService service;

    @GetMapping("/user/list") public CommonResult<List<User>> users() { return success(service.listUsers()); }
    @GetMapping("/project/list") public CommonResult<List<Project>> projects(@RequestParam(required = false) String keyword, @RequestParam(required = false) String status) { return success(service.listProjects(keyword, status)); }
    @GetMapping("/project/detail") public CommonResult<ProjectDetail> project(@RequestParam Long id) { return success(service.getProjectDetail(id)); }
    @PostMapping("/project/create") public CommonResult<Project> createProject(@Valid @RequestBody ProjectSave r) { return success(service.createProject(r)); }
    @PutMapping("/project/update") public CommonResult<Project> updateProject(@Valid @RequestBody ProjectSave r) { return success(service.updateProject(r)); }
    @PutMapping("/project/toggle-pin") public CommonResult<Project> pin(@RequestParam Long id) { return success(service.toggleProjectPin(id)); }
    @PutMapping("/project/save-members") public CommonResult<Project> members(@Valid @RequestBody MembersSave r) { return success(service.saveProjectMembers(r)); }
    @GetMapping("/task/list") public CommonResult<List<Task>> tasks(@Valid TaskQuery q) { return success(service.getTaskList(q)); }
    @PostMapping("/task/create") public CommonResult<TaskCreated> createTask(@Valid @RequestBody TaskCreate r) { return success(service.createTask(r)); }
    @PutMapping("/task/update") public CommonResult<Task> updateTask(@RequestBody JsonNode r) { return success(service.updateTask(r)); }
    @PutMapping("/task/recycle") public CommonResult<Boolean> recycleTask(@RequestParam Long id) { service.recycleTask(id); return success(true); }
    @PostMapping("/task/create-subtask") public CommonResult<Task> createSubtask(@Valid @RequestBody SubtaskCreate r) { return success(service.createSubtask(r)); }
    @DeleteMapping("/task/delete-subtask") public CommonResult<Boolean> deleteSubtask(@RequestParam Long id) { service.deleteSubtask(id); return success(true); }
    @PutMapping("/task/toggle-subtask") public CommonResult<Task> toggle(@Valid @RequestBody Toggle r) { return success(service.toggleSubtask(r)); }
    @PutMapping("/task/transition") public CommonResult<Task> transition(@Valid @RequestBody Transition r) { return success(service.transitionTask(r)); }
    @GetMapping("/comment/list") public CommonResult<List<Comment>> comments(@RequestParam Long taskId) { return success(service.listComments(taskId)); }
    @PostMapping("/comment/create") public CommonResult<Comment> comment(@Valid @RequestBody CommentCreate r) { return success(service.createComment(r)); }
    @GetMapping("/project/files") public CommonResult<List<ProjectFile>> files(@RequestParam Long projectId) { return success(service.listProjectFiles(projectId)); }
    @PutMapping("/task/remove-file") public CommonResult<Task> removeFile(@Valid @RequestBody RemoveFile r) { return success(service.removeTaskFile(r)); }
    @GetMapping("/activity/list") public CommonResult<List<Activity>> activities(@RequestParam(required = false) Long projectId, @RequestParam(required = false) Long taskId) { return success(service.listActivities(projectId, taskId)); }
    @GetMapping("/draft/list") public CommonResult<List<Map<String, Object>>> drafts(@RequestParam(required = false) Long projectId) { return success(service.listTaskDrafts(projectId)); }
    @PostMapping("/draft/save") public CommonResult<Map<String, Object>> draft(@RequestBody JsonNode r) { return success(service.saveTaskDraft(r)); }
    @DeleteMapping("/draft/delete") public CommonResult<Boolean> deleteDraft(@RequestParam Long id) { service.deleteTaskDraft(id); return success(true); }
    @GetMapping("/label/list") public CommonResult<List<Label>> labels() { return success(service.listLabels()); }
}

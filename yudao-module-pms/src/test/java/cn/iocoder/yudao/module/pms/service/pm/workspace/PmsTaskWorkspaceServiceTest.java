package cn.iocoder.yudao.module.pms.service.pm.workspace;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.pms.controller.admin.pm.workspace.vo.PmsTaskWorkspaceVO.*;
import cn.iocoder.yudao.module.pms.dal.dataobject.pm.project.PmsProjectDO;
import cn.iocoder.yudao.module.pms.dal.dataobject.pm.workitem.PmsWorkItemDO;
import cn.iocoder.yudao.module.pms.dal.mysql.pm.project.PmsProjectMapper;
import cn.iocoder.yudao.module.pms.dal.mysql.pm.workitem.PmsWorkItemMapper;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import java.time.LocalDateTime;
import java.util.*;
import static cn.iocoder.yudao.module.pms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Import(PmsTaskWorkspaceServiceImpl.class)
class PmsTaskWorkspaceServiceTest extends BaseDbUnitTest {
    @Resource private PmsTaskWorkspaceService service;
    @Resource private PmsWorkItemMapper tasks;
    @Resource private PmsProjectMapper projects;
    @MockitoBean private AdminUserApi users;
    @MockitoBean private DeptApi depts;
    @MockitoBean private PermissionApi permissions;
    @MockitoBean private FileMapper files;
    private Project project;

    @BeforeEach void setup() {
        when(users.getUser(anyLong())).thenAnswer(i -> new AdminUserRespDTO().setId(i.getArgument(0)).setNickname("user"));
        when(users.getUserListBySubordinate(anyLong())).thenReturn(List.of());
        when(files.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of());
        login(1);
        ProjectSave r = new ProjectSave(); r.setName("Workspace"); r.setLeadId(100L);
        r.setInitialMembers(List.of(new Member(100L, 4), new Member(103L, 3), new Member(104L, 4)));
        project = service.createProject(r);
    }
    @AfterEach void logout() { SecurityContextHolder.clearContext(); }
    private static void login(long id) {
        LoginUser user = new LoginUser(); user.setId(id); user.setUserType(2);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }
    private static JsonNode json(String value) { return JsonUtils.parseObject(value, JsonNode.class); }
    private Task create(Long assignee, String state) {
        TaskCreate r = new TaskCreate(); r.setProjectId(project.id()); r.setTitle("Task"); r.setPriority("medium"); r.setAssigneeId(assignee); r.setStatus(state);
        return service.createTask(r).task();
    }
    private Task action(Task t, String action) { return service.transitionTask(new Transition(t.id(), action, null)); }
    private TaskCreate req() {
        TaskCreate r = new TaskCreate(); r.setProjectId(project.id()); r.setTitle("Task"); r.setPriority("high"); r.setStatus("backlog"); return r;
    }
    private Task child(Task parent, long assignee, boolean approval) {
        return service.createSubtask(new SubtaskCreate(parent.id(), "Step", assignee, false, approval));
    }
    private Task patch(Task t, String fields) { return service.updateTask(json("{\"id\":" + t.id() + "," + fields + "}")); }
    private static void denied(ErrorCode code, Runnable runnable) {
        ServiceException e = assertThrows(ServiceException.class, runnable::run); assertEquals(code.getCode(), e.getCode()); assertEquals(code.getMsg(), e.getMessage());
    }
    private Task workBy103() {
        Task t = create(103L, "backlog"); login(103); t = action(t, "accept"); return action(t, "start");
    }
    @Test void entryStatesAndCreateTimeChildren() {
        Task self = create(1L, "todo"); assertEquals("todo", self.status()); assertNotNull(self.acceptedAt());
        Task other = create(103L, "backlog"); assertEquals("backlog", other.status()); assertNull(other.acceptedAt());
        Task personal = child(self, 1, false); assertEquals("todo", personal.status()); assertNull(personal.acceptedAt());
        Task delegated = child(self, 103, false); assertEquals("backlog", delegated.status());
        TaskCreate r = req(); r.setAssigneeId(103L); r.setSubtasks(List.of(json("\"checklist\"")));
        assertEquals("backlog", service.createTask(r).subtasks().get(0).status());
    }
    @Test void acceptRequiresCurrentAssigneeAndAssignment() {
        Task t = create(103L, "backlog"); denied(WORKSPACE_ASSIGNEE_ONLY, () -> action(t, "accept"));
        Task unassigned = create(null, "backlog"); denied(WORKSPACE_ASSIGN_FIRST, () -> action(unassigned, "accept"));
        login(103); assertEquals("todo", action(t, "accept").status());
    }
    @Test void startTimestampIsWrittenOnceAcrossRejectAndResubmit() {
        Task t = workBy103(); String started = t.actualStartTime(); assertNotNull(started); assertEquals(10, t.progress());
        Task review = action(t, "submitReview"); login(100);
        Task rejected = service.transitionTask(new Transition(review.id(), "reject", json("{\"reason\":\"changes\"}")));
        login(103); assertEquals(started, action(rejected, "submitReview").actualStartTime());
        assertEquals(started, tasks.selectById(t.id()).getActualStartTime().atZone(java.time.ZoneId.systemDefault()).toInstant().toString());
    }
    @Test void unfinishedChildrenHardBlockReviewAndProgressIsDerived() {
        Task parent = workBy103(); Task step = child(parent, 103, false);
        denied(WORKSPACE_UNFINISHED_SUBTASKS_BLOCKED, () -> action(parent, "submitReview"));
        denied(WORKSPACE_PROGRESS_AUTO_DERIVED, () -> service.transitionTask(new Transition(parent.id(), "updateProgress", json("{\"progress\":50}"))));
        service.toggleSubtask(new Toggle(step.id(), true)); assertEquals(100, tasks.selectById(parent.id()).getProgress());
        assertEquals("review", action(parent, "submitReview").status());
    }
    @Test void assigneeCannotApproveOwnWorkEvenWhenAdmin() {
        login(100); Task t = create(100L, "todo"); t = action(t, "start"); Task review = action(t, "submitReview");
        denied(WORKSPACE_REVIEWER_ONLY, () -> action(review, "approve")); login(1); Task done = action(review, "approve"); assertNotNull(done.completedAt());
    }
    @Test void rejectNeedsReasonAndIncrementsReturnCount() {
        Task review = action(workBy103(), "submitReview"); login(100);
        denied(WORKSPACE_REASON_REQUIRED, () -> action(review, "reject"));
        denied(WORKSPACE_REASON_REQUIRED, () -> service.transitionTask(new Transition(review.id(), "reject", json("{\"reason\":\"  \"}"))));
        Task rejected = service.transitionTask(new Transition(review.id(), "reject", json("{\"reason\":\" repair \"}")));
        assertEquals(1, rejected.returnCount()); assertEquals("repair", rejected.returnReason()); assertEquals(80, rejected.progress()); assertEquals("in_progress", rejected.status());
    }
    @Test void depthThreeAndCycleAreRejected() {
        Task root = create(1L, "todo"); Task second = child(root, 1, true); Task third = child(second, 1, true);
        denied(WORKSPACE_MAX_DEPTH_REACHED, () -> child(third, 1, true));
        tasks.updateById(new PmsWorkItemDO().setId(root.id()).setParentId(second.id()));
        denied(WORKSPACE_MAX_DEPTH_REACHED, () -> child(root, 1, true));
    }
    @Test void reassignmentArchivesOnlyOldPersonalStepsAndHidesFromNewAssignee() {
        Task parent = workBy103(); Task old = child(parent, 103, false); Task delegated = child(parent, 100, true);
        login(1); Task reassigned = patch(parent, "\"assigneeId\":100"); assertEquals(1, reassigned.subtaskTotal());
        assertEquals(103L, tasks.selectById(old.id()).getArchivedOwnerId()); assertNull(tasks.selectById(delegated.id()).getArchivedOwnerId());
        login(100); assertFalse(service.getProjectDetail(project.id()).tasks().stream().anyMatch(t -> t.id().equals(old.id())));
        denied(WORKSPACE_FORBIDDEN, () -> service.listComments(old.id()));
        login(103); assertTrue(service.getProjectDetail(project.id()).tasks().stream().anyMatch(t -> t.id().equals(old.id())));
        denied(WORKSPACE_SUBTASKS_LOCKED, () -> service.toggleSubtask(new Toggle(old.id(), true)));
    }
    @Test void firstAssigneeAdoptsUnclaimedChecklist() {
        TaskCreate r = req(); r.setSubtasks(List.of(json("\"unclaimed\""))); TaskCreated created = service.createTask(r);
        Task updated = patch(created.task(), "\"assigneeId\":103"); assertEquals(1, updated.subtaskTotal());
        PmsWorkItemDO adopted = tasks.selectById(created.subtasks().get(0).id()); assertEquals(103L, adopted.getAssigneeUserId());
    }
    @Test void readMemberCannotWriteAndDemotionRevokesAssigneeRights() {
        Task parent = create(103L, "backlog"); login(104);
        denied(WORKSPACE_FORBIDDEN, () -> create(104L, "backlog")); denied(WORKSPACE_FORBIDDEN, () -> patch(parent, "\"title\":\"no\""));
        login(1); service.saveProjectMembers(new MembersSave(project.id(), List.of(new Member(103L, 4), new Member(104L, 4))));
        login(103); denied(WORKSPACE_ASSIGNEE_ONLY, () -> action(parent, "accept"));
    }
    @Test void draftOwnershipCannotBeSpoofed() {
        login(103); Map<String, Object> d = service.saveTaskDraft(json("{\"projectId\":" + project.id() + ",\"title\":\"secret\",\"creatorId\":100}"));
        assertEquals(103L, d.get("creatorId")); assertEquals(1, service.listTaskDrafts(null).size());
        login(100); assertTrue(service.listTaskDrafts(project.id()).isEmpty()); service.deleteTaskDraft(((Number) d.get("id")).longValue());
        Map<String, Object> copy = service.saveTaskDraft(json("{\"id\":" + d.get("id") + ",\"projectId\":" + project.id() + "}")); assertNotEquals(d.get("id"), copy.get("id"));
        login(103); assertEquals("secret", service.listTaskDrafts(project.id()).get(0).get("title"));
    }
    @Test void leadAutoAdminAndOwnerProtected() {
        assertEquals(2, project.members().stream().filter(m -> m.userId() == 100).findFirst().orElseThrow().level());
        denied(WORKSPACE_OWNER_PROTECTED, () -> service.saveProjectMembers(new MembersSave(project.id(), List.of(new Member(1L, 2)))));
        Project updated = service.saveProjectMembers(new MembersSave(project.id(), List.of(new Member(100L, 4))));
        assertEquals(1, updated.members().stream().filter(m -> m.userId() == 1).findFirst().orElseThrow().level());
        assertEquals(2, updated.members().stream().filter(m -> m.userId() == 100).findFirst().orElseThrow().level());
    }
    @Test void privateOpenAndSuperAdminVisibility() {
        login(200); assertTrue(service.listProjects(null, null).isEmpty()); denied(WORKSPACE_FORBIDDEN, () -> service.getProjectDetail(project.id()));
        projects.updateById(new PmsProjectDO().setId(project.id()).setOpenStatus(true)); assertEquals(1, service.listProjects(null, null).size());
        denied(WORKSPACE_FORBIDDEN, () -> create(200L, "backlog"));
        projects.updateById(new PmsProjectDO().setId(project.id()).setOpenStatus(false)); when(permissions.hasAnyRoles(200L, "super_admin")).thenReturn(true);
        assertEquals(1, service.listProjects(null, null).size()); assertNotNull(create(103L, "backlog"));
    }
    @Test void personalStepsHaveNoWorkflowAndOnlyCreatorCanToggle() {
        Task parent = create(1L, "todo"); Task step = child(parent, 1, false);
        denied(WORKSPACE_PERSONAL_STEP_NO_WORKFLOW, () -> action(step, "start"));
        login(100); denied(WORKSPACE_SUBTASKS_LOCKED, () -> service.toggleSubtask(new Toggle(step.id(), true)));
        login(1); service.deleteSubtask(step.id()); assertNull(tasks.selectById(step.id()));
    }
    @Test void assignmentAndStartDateLocksAndProgressValidation() {
        Task t = workBy103(); login(1); denied(WORKSPACE_START_DATE_LOCKED, () -> patch(t, "\"startDate\":\"2020-01-01\""));
        denied(WORKSPACE_ASSIGN_FIRST, () -> patch(t, "\"assigneeId\":null")); login(103);
        denied(WORKSPACE_INVALID_PROGRESS, () -> service.transitionTask(new Transition(t.id(), "updateProgress", json("{\"progress\":0}"))));
        Task review = action(t, "submitReview"); login(1); denied(WORKSPACE_ASSIGNEE_LOCKED, () -> patch(review, "\"assigneeId\":100"));
    }
    @Test void nullUpdatesClearDatesAndUnassignBacklog() {
        Task t = create(103L, "backlog"); patch(t, "\"startDate\":\"2026-12-01\",\"dueDate\":\"2026-12-05\"");
        Task updated = patch(t, "\"assigneeId\":null,\"startDate\":null,\"dueDate\":null");
        assertNull(updated.assigneeId()); assertNull(updated.startDate()); assertNull(tasks.selectById(t.id()).getEndTime());
    }
    @Test void commentsAndActivitiesMatchContract() {
        Task t = create(1L, "todo"); Comment first = service.createComment(new CommentCreate(t.id(), null, " hello "));
        Comment reply = service.createComment(new CommentCreate(t.id(), first.id(), "reply")); assertEquals(first.id(), reply.parentId()); assertEquals("hello", first.content());
        assertEquals(2, service.listComments(t.id()).size()); assertTrue(service.listActivities(project.id(), t.id()).stream().anyMatch(a -> a.actionCode().equals("comment_added")));
        assertTrue(service.listActivities(project.id(), null).stream().anyMatch(a -> a.taskId() == null && a.actionCode().equals("project_created")));
    }
    @Test void fileValidationLinkExclusivityMetadataAndRemoval() {
        FileDO f = FileDO.builder().id(77L).url("http://files/a.pdf").name("Report.pdf").type("application/pdf").size(42L).build(); f.setCreator("103"); f.setCreateTime(LocalDateTime.now());
        when(files.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of(f));
        TaskCreate r = req(); r.setFileUrls(List.of(f.getUrl())); Task t = service.createTask(r).task();
        ProjectFile linked = service.listProjectFiles(project.id()).get(0); assertEquals("Report.pdf", linked.name()); assertEquals(42L, linked.size()); assertEquals(103L, linked.creatorId());
        denied(WORKSPACE_FILE_ALREADY_LINKED, () -> service.createTask(r));
        Task updated = service.removeTaskFile(new RemoveFile(t.id(), f.getUrl())); assertTrue(updated.fileUrls().isEmpty());
        assertTrue(service.listActivities(project.id(), t.id()).stream().anyMatch(a -> a.actionCode().equals("file_removed")));
    }
    @Test void pinIsPerUser() {
        assertTrue(service.toggleProjectPin(project.id()).pinned()); login(100); assertFalse(service.getProjectDetail(project.id()).project().pinned());
        login(1); assertFalse(service.toggleProjectPin(project.id()).pinned());
    }
    @Test void childLimitAndRoutingLocks() {
        TaskCreate r = req(); r.setAssigneeId(1L); r.setStatus("todo");
        r.setSubtasks(java.util.stream.IntStream.range(0, 100).mapToObj(i -> json("\"step\"" )).toList());
        Task parent = service.createTask(r).task(); assertEquals(100, parent.subtaskTotal());
        denied(WORKSPACE_SUBTASK_LIMIT_REACHED, () -> child(parent, 1, false));
        Task workflow = child(create(1L, "todo"), 1, true); action(workflow, "start");
        denied(WORKSPACE_ROUTING_LOCKED, () -> patch(workflow, "\"requiresApprovalFlag\":false"));
    }
    @Test void fileFallbackAndAssigneeCanOnlyPatchAttachments() {
        Task parent = create(103L, "backlog"); login(103); action(parent, "accept");
        denied(WORKSPACE_FORBIDDEN, () -> patch(parent, "\"title\":\"forbidden\""));
        assertNotNull(patch(parent, "\"fileUrls\":[]"));
        tasks.updateById(new PmsWorkItemDO().setId(parent.id()).setFileUrls(List.of("http://files/a.txt", "http://files/b.txt")));
        List<ProjectFile> fallback = service.listProjectFiles(project.id()); assertEquals(2, fallback.size());
        assertEquals("a.txt", fallback.get(0).name()); assertNotEquals(fallback.get(0).id(), fallback.get(1).id());
        login(1); assertEquals("Renamed", patch(parent, "\"title\":\"Renamed\"").title());
    }
    @Test void projectManagerMayRemoveThemself() {
        service.saveProjectMembers(new MembersSave(project.id(), List.of(new Member(103L, 2)))); login(103);
        Project updated = service.saveProjectMembers(new MembersSave(project.id(), List.of()));
        assertFalse(updated.members().stream().anyMatch(m -> m.userId() == 103));
        denied(WORKSPACE_FORBIDDEN, () -> service.getProjectDetail(project.id()));
    }
    @Test void invalidInputCannotPartiallyCreateTasks() {
        TaskCreate r = req(); r.setSubtasks(List.of(json("{}"))); denied(WORKSPACE_INVALID_SUBTASKS, () -> service.createTask(r)); assertEquals(0, tasks.selectCount());
        r.setSubtasks(List.of()); r.setPriority("bogus"); denied(WORKSPACE_INVALID_PRIORITY, () -> service.createTask(r));
    }
}

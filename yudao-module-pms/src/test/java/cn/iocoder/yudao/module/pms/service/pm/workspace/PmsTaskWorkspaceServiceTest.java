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
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.pms.dal.dataobject.pm.workitem.PmsWorkItemLabelDO;
import cn.iocoder.yudao.module.pms.dal.dataobject.pm.workitem.PmsWorkItemStatusDO;
import cn.iocoder.yudao.module.pms.dal.mysql.pm.workitem.PmsWorkItemLabelMapper;
import cn.iocoder.yudao.module.pms.dal.mysql.pm.workitem.PmsWorkItemStatusMapper;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.stream.Stream;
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
    @Resource private PmsWorkItemStatusMapper statuses;
    @Resource private PmsWorkItemLabelMapper labels;
    @Resource private javax.sql.DataSource dataSource;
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
    @ParameterizedTest
    @CsvSource({"1,103,103,false,false", "1,100,100,false,false", "103,103,103,false,false", "103,103,103,true,true",
            "1,1,1,false,true", "100,100,100,false,true", "103,100,103,false,true", "103,100,1,false,true",
            "1,103,104,false,false", "1,103,100,false,true", "1,,100,false,false"})
    void reviewPermissionMatrix(long creator, Long assignee, long actor, boolean nested, boolean allowed) {
        login(creator); Task t = nested ? child(create(creator, "todo"), assignee, true) : create(assignee, "backlog");
        login(actor);
        for (String action : List.of("approve", "reject")) {
            state(t, "review"); tasks.updateById(new PmsWorkItemDO().setId(t.id()).setProgress(100));
            Transition request = new Transition(t.id(), action, json("{\"reason\":\"repair\"}"));
            if (allowed) assertEquals(action.equals("approve") ? "done" : "in_progress", service.transitionTask(request).status());
            else denied(WORKSPACE_REVIEWER_ONLY, () -> service.transitionTask(request));
        }
    }
    @Test void demotedCreatorCannotReviewDelegatedTask() {
        login(103); Task t = create(100L, "backlog"); state(t, "review"); login(1);
        service.saveProjectMembers(new MembersSave(project.id(), List.of(new Member(103L, 4)))); login(103);
        denied(WORKSPACE_REVIEWER_ONLY, () -> action(t, "approve"));
    }
    @Test void rejectNeedsReasonAndIncrementsReturnCount() {
        Task review = action(workBy103(), "submitReview"); login(100);
        denied(WORKSPACE_REASON_REQUIRED, () -> action(review, "reject"));
        denied(WORKSPACE_REASON_REQUIRED, () -> service.transitionTask(new Transition(review.id(), "reject", json("{\"reason\":\"  \"}"))));
        Task rejected = service.transitionTask(new Transition(review.id(), "reject", json("{\"reason\":\" repair \"}")));
        assertEquals(1, rejected.returnCount()); assertEquals("repair", rejected.returnReason()); assertEquals(80, rejected.progress()); assertEquals("in_progress", rejected.status());
    }
    @Test void childProgressRollsUpAsEqualWeightAverage() {
        Task parent = create(1L, "todo"), first = child(parent, 1, true);
        for (int i = 0; i < 4; i++) child(parent, 1, true);
        action(first, "start"); service.transitionTask(new Transition(first.id(), "updateProgress", json("{\"progress\":26}")));
        assertEquals(5, tasks.selectById(parent.id()).getProgress());
    }
    @Test void allReviewChildrenAreCappedAtNinetyNine() {
        Task parent = create(1L, "todo"), first = child(parent, 1, true), second = child(parent, 1, true);
        action(first, "start"); action(first, "submitReview"); action(second, "start"); action(second, "submitReview");
        assertEquals(99, tasks.selectById(parent.id()).getProgress());
    }
    @Test void allDoneChildrenReachOneHundred() {
        Task parent = create(1L, "todo"), first = child(parent, 1, false), second = child(parent, 1, false);
        service.toggleSubtask(new Toggle(first.id(), true)); service.toggleSubtask(new Toggle(second.id(), true));
        assertEquals(100, tasks.selectById(parent.id()).getProgress());
    }
    @Test void doneChildWithStaleZeroProgressCountsAsOneHundred() {
        Task parent = create(1L, "todo"), first = child(parent, 1, false), second = child(parent, 1, false);
        state(first, "done"); service.toggleSubtask(new Toggle(second.id(), false));
        assertEquals(0, tasks.selectById(first.id()).getProgress()); assertEquals(50, tasks.selectById(parent.id()).getProgress());
    }
    @ParameterizedTest @CsvSource({"-10,0", "150,50"})
    void childProgressIsClampedBeforeAveraging(int progress, int expected) {
        Task parent = create(1L, "todo"), first = child(parent, 1, true); child(parent, 1, false);
        tasks.updateById(new PmsWorkItemDO().setId(first.id()).setProgress(progress));
        assertEquals(expected, patch(parent, "\"title\":\"Recalculate\"").progress());
    }
    @Test void rejectionProgressSurvivesCompletedChildrenAndSubsequentReads() {
        Task parent = workBy103(); Task step = child(parent, 103, false);
        service.toggleSubtask(new Toggle(step.id(), true));
        Task review = action(parent, "submitReview"); login(100);
        Task rejected = service.transitionTask(new Transition(review.id(), "reject", json("{\"reason\":\"add evidence\"}")));
        assertEquals(80, rejected.progress());
        assertEquals(1, rejected.subtaskTotal()); assertEquals(1, rejected.subtaskDone());
        TaskQuery q = new TaskQuery(); q.setProjectId(project.id()); q.setTopOnly(true);
        assertEquals(80, service.getTaskList(q).get(0).progress());
        assertEquals(80, service.getProjectDetail(project.id()).tasks().stream()
                .filter(t -> t.id().equals(parent.id())).findFirst().orElseThrow().progress());
        login(103); assertEquals(100, action(rejected, "submitReview").progress());
    }
    @Test void depthTenAllowedAndEleventhRejected() {
        Task root = create(1L, "todo"), last = root;
        for (int depth = 2; depth <= 10; depth++) last = child(last, 1, true);
        Task tenth = last; denied(WORKSPACE_MAX_DEPTH_REACHED, () -> child(tenth, 1, true));
        action(tenth, "start");
        assertEquals(10, tasks.selectCount());
        assertTrue(service.getProjectDetail(project.id()).tasks().stream().allMatch(t -> t.progress() == 10));
    }
    @Test void cyclicAncestorsRejectFurtherSplitting() {
        Task root = create(1L, "todo"), second = child(root, 1, true);
        tasks.updateById(new PmsWorkItemDO().setId(root.id()).setParentId(second.id()));
        denied(WORKSPACE_MAX_DEPTH_REACHED, () -> child(root, 1, true));
    }
    @ParameterizedTest @ValueSource(longs = {103, 104})
    void recycleRequiresProjectManager(long actor) {
        Task t = create(103L, "backlog"); login(actor);
        denied(WORKSPACE_FORBIDDEN, () -> service.recycleTask(t.id()));
        assertEquals(1, tasks.selectById(t.id()).getLifecycleStatus());
    }
    @ParameterizedTest @ValueSource(longs = {1, 100, 103, 200})
    void projectOwnerLeadAdminAndSuperAdminCanRecycle(long actor) {
        Task t = create(1L, "todo");
        if (actor == 103) service.saveProjectMembers(new MembersSave(project.id(), List.of(new Member(103L, 2))));
        if (actor == 200) when(permissions.hasAnyRoles(200L, "super_admin")).thenReturn(true);
        login(actor); service.recycleTask(t.id()); assertEquals(3, tasks.selectById(t.id()).getLifecycleStatus());
    }
    @Test void recycleRetainsEntireSubtreeIncludingArchivedPersonalSteps() {
        login(103); Task root = create(103L, "todo"), branch = child(root, 103, true), leaf = child(branch, 103, true), archived = child(root, 103, false);
        login(1); patch(root, "\"assigneeId\":100"); assertEquals(103L, tasks.selectById(archived.id()).getArchivedOwnerId());
        Task unrelated = create(1L, "todo"); LocalDateTime before = LocalDateTime.now(); service.recycleTask(root.id());
        for (Task t : List.of(root, branch, leaf, archived)) {
            PmsWorkItemDO row = tasks.selectById(t.id()); assertNotNull(row); assertEquals(3, row.getLifecycleStatus());
            assertNotNull(row.getRecycleTime()); assertFalse(row.getRecycleTime().isBefore(before)); assertEquals(t.parentId(), row.getParentId());
        }
        assertEquals(5, tasks.selectCount()); assertEquals(1, tasks.selectById(unrelated.id()).getLifecycleStatus());
        assertEquals(List.of(unrelated.id()), service.getProjectDetail(project.id()).tasks().stream().map(Task::id).toList());
        TaskQuery q = new TaskQuery(); q.setProjectId(project.id());
        assertEquals(List.of(unrelated.id()), service.getTaskList(q).stream().map(Task::id).toList());
        denied(WORKSPACE_TASK_NOT_FOUND, () -> action(root, "start"));
    }
    @Test void recycleActivityRemainsVisibleAtProjectLevel() {
        Task root = create(1L, "todo"); child(root, 1, true); service.recycleTask(root.id());
        List<Activity> deleted = service.listActivities(project.id(), null).stream().filter(a -> a.actionCode().equals("task_deleted")).toList();
        assertEquals(1, deleted.size()); assertNull(deleted.get(0).taskId());
        assertEquals(Map.of("code", root.code(), "title", root.title(), "descendantCount", 1), deleted.get(0).actionParams());
        Task nested = child(create(1L, "todo"), 1, true); service.recycleTask(nested.id());
        assertTrue(service.listActivities(project.id(), null).stream().anyMatch(a -> a.actionCode().equals("task_deleted")
                && a.actionParams().equals(Map.of("code", nested.code(), "title", "", "descendantCount", 0))));
    }
    @Test void recycleFreesAttachmentsWithoutErasingTheirMetadata() {
        FileDO f = FileDO.builder().id(77L).url("http://files/recycled.pdf").name("Report.pdf").build();
        when(files.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of(f));
        TaskCreate r = req(); r.setFileUrls(List.of(f.getUrl())); Task old = service.createTask(r).task();
        denied(WORKSPACE_FILE_ALREADY_LINKED, () -> service.createTask(r)); service.recycleTask(old.id());
        assertTrue(service.listProjectFiles(project.id()).isEmpty()); assertEquals(List.of(f.getUrl()), tasks.selectById(old.id()).getFileUrls());
        Task replacement = service.createTask(r).task(); assertEquals(List.of(f.getUrl()), replacement.fileUrls()); assertNotEquals(old.code(), replacement.code());
    }
    @ParameterizedTest @CsvSource({"backlog,75,0", "todo,100,0", "in_progress,100,99", "in_progress,0,10", "in_progress,-1,10",
            "in_progress,42,42", "review,20,100", "done,0,100"})
    void recyclingLastChildRestoresLeafProgress(String status, int progress, int expected) {
        Task parent = create(1L, "todo"), step = child(parent, 1, true); state(parent, status);
        tasks.updateById(new PmsWorkItemDO().setId(parent.id()).setProgress(progress)); service.recycleTask(step.id());
        assertEquals(expected, tasks.selectById(parent.id()).getProgress());
    }
    @Test void recyclingCyclicSubtreeTerminatesAndRetainsRows() {
        Task root = create(1L, "todo"), step = child(root, 1, true);
        tasks.updateById(new PmsWorkItemDO().setId(root.id()).setParentId(step.id())); service.recycleTask(root.id());
        assertEquals(3, tasks.selectById(root.id()).getLifecycleStatus()); assertEquals(3, tasks.selectById(step.id()).getLifecycleStatus());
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
    @Test void enabledDirectoryUsesDepartmentLeadersAndNeverSelf() {
        when(users.getUserListByStatus(0)).thenReturn(List.of(
                new AdminUserRespDTO().setId(100L).setNickname("yudao").setAvatar("avatar").setDeptId(10L),
                new AdminUserRespDTO().setId(103L).setNickname("yuanma").setDeptId(10L),
                new AdminUserRespDTO().setId(104L).setNickname("test").setDeptId(20L),
                new AdminUserRespDTO().setId(105L).setDeptId(30L), new AdminUserRespDTO().setId(106L)));
        when(depts.getDept(10L)).thenReturn(new DeptRespDTO().setId(10L).setLeaderUserId(100L));
        when(depts.getDept(20L)).thenReturn(new DeptRespDTO().setId(20L));
        when(depts.getDept(30L)).thenReturn(new DeptRespDTO().setId(30L).setLeaderUserId(105L));
        when(depts.getParentDeptList(10L)).thenReturn(List.of(
                new DeptRespDTO().setId(9L).setLeaderUserId(100L), new DeptRespDTO().setId(8L),
                new DeptRespDTO().setId(7L).setLeaderUserId(1L), new DeptRespDTO().setId(6L).setLeaderUserId(2L)));
        when(depts.getParentDeptList(20L)).thenReturn(List.of(new DeptRespDTO().setId(9L).setLeaderUserId(100L)));
        when(depts.getParentDeptList(30L)).thenReturn(List.of(new DeptRespDTO().setId(9L).setLeaderUserId(105L)));
        List<User> directory = service.listUsers();
        assertEquals(List.of(100L, 103L, 104L, 105L, 106L), directory.stream().map(User::id).toList());
        assertEquals(new User(100L, "yudao", "avatar", 10L, 1L), directory.get(0));
        assertEquals(100L, directory.get(1).managerId()); assertEquals(100L, directory.get(2).managerId());
        assertNull(directory.get(3).managerId()); assertNull(directory.get(4).managerId());
        verify(users).getUserListByStatus(0);
        logout(); denied(WORKSPACE_FORBIDDEN, () -> service.listUsers());
    }
    @Test void facadeCreatesExactlyFiveWorkspaceStatuses() {
        List<PmsWorkItemStatusDO> rows = statuses.selectList(PmsWorkItemStatusDO::getProjectId, project.id());
        assertEquals(5, rows.size());
        assertEquals(Set.of("BACKLOG", "TODO", "IN_PROGRESS", "REVIEW", "DONE"),
                rows.stream().map(PmsWorkItemStatusDO::getSystemCode).collect(java.util.stream.Collectors.toSet()));
        assertEquals(1, rows.stream().filter(PmsWorkItemStatusDO::getDefaultStatus).count());
    }
    @Test void labelDirectoryOnlyIncludesSharedProjectZero() {
        PmsWorkItemLabelDO shared = new PmsWorkItemLabelDO().setName("shared").setColor("blue").setProjectId(0L); labels.insert(shared);
        labels.insert(new PmsWorkItemLabelDO().setName("private").setColor("red").setProjectId(project.id()));
        assertEquals(List.of(new Label(shared.getId(), "shared", "blue")), service.listLabels());
    }
    @Test void collaboratorRemoveReaddRemoveSurvivesLegacyUniqueKey() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("ALTER TABLE pms_work_item_member ADD CONSTRAINT workspace_member_legacy_key UNIQUE (tenant_id, project_id, work_item_id, user_id, deleted)");
        try {
            Task t = create(1L, "todo"), other = create(1L, "todo");
            patch(other, "\"collaboratorIds\":[103]");
            for (int cycle = 0; cycle < 3; cycle++) {
                assertEquals(List.of(103L, 104L), patch(t, "\"collaboratorIds\":[103,104]").collaboratorIds());
                assertTrue(patch(t, "\"collaboratorIds\":[]").collaboratorIds().isEmpty());
            }
            patch(t, "\"collaboratorIds\":[103,104]");
            assertEquals(List.of(104L), patch(t, "\"assigneeId\":103").collaboratorIds());
            patch(t, "\"assigneeId\":1"); patch(t, "\"collaboratorIds\":[103,104]");
            assertEquals(List.of(104L), patch(t, "\"assigneeId\":103").collaboratorIds());
            assertEquals(List.of(103L), patch(other, "\"title\":\"kept\"").collaboratorIds());
            Task backlog = create(103L, "backlog"); patch(backlog, "\"collaboratorIds\":[104]");
            assertEquals(List.of(104L), patch(backlog, "\"assigneeId\":null").collaboratorIds());
        } finally { jdbc.execute("ALTER TABLE pms_work_item_member DROP CONSTRAINT workspace_member_legacy_key"); }
    }
    private void state(Task t, String value) {
        PmsWorkItemStatusDO row = statuses.selectList(PmsWorkItemStatusDO::getProjectId, project.id()).stream()
                .filter(s -> s.getSystemCode().equals(value.toUpperCase(Locale.ROOT))).findFirst().orElseThrow();
        tasks.updateById(new PmsWorkItemDO().setId(t.id()).setStatusId(row.getId()).setStatus(row.getStatusType()));
    }
    @ParameterizedTest
    @CsvSource({"backlog,100,", "backlog,,", "todo,100,", "todo,,assignFirst", "in_progress,100,", "in_progress,,assignFirst",
            "review,103,", "review,100,assigneeLocked", "review,,assigneeLocked", "done,103,", "done,100,assigneeLocked", "done,,assigneeLocked"})
    void assigneeChangeMatrix(String status, Long next, String error) {
        Task t = create(103L, "backlog"); state(t, status);
        if (error == null) assertEquals(next, patch(t, "\"assigneeId\":" + next).assigneeId());
        else assertEquals("task.reasons." + error, assertThrows(ServiceException.class, () -> patch(t, "\"assigneeId\":" + next)).getMessage());
    }
    @ParameterizedTest @ValueSource(strings = {"backlog", "todo", "in_progress", "review", "done"})
    void subtaskCannotBeUnassigned(String status) {
        Task step = child(create(1L, "todo"), 103, true); state(step, status);
        denied(WORKSPACE_INVALID_ASSIGNEE, () -> patch(step, "\"assigneeId\":null"));
    }
    private static Stream<Arguments> transitionCases() {
        Map<String, String> from = Map.of("accept", "backlog", "start", "todo", "updateProgress", "in_progress",
                "submitReview", "in_progress", "approve", "review", "reject", "review");
        return Stream.of("backlog", "todo", "in_progress", "review", "done").flatMap(status -> from.entrySet().stream()
                .map(e -> Arguments.of(status, e.getKey(), status.equals(e.getValue()))));
    }
    @ParameterizedTest @MethodSource("transitionCases")
    void transitionStateMatrix(String status, String action, boolean allowed) {
        Task t = create(1L, "todo"); state(t, status);
        if (Set.of("approve", "reject").contains(action)) login(100);
        Transition request = new Transition(t.id(), action, json("{\"progress\":50,\"reason\":\" repair \"}"));
        if (!allowed) { denied(WORKSPACE_INVALID_STATE, () -> service.transitionTask(request)); return; }
        Task updated = service.transitionTask(request);
        switch (action) {
            case "accept" -> { assertEquals("todo", updated.status()); assertNotNull(updated.acceptedAt()); }
            case "start" -> { assertEquals("in_progress", updated.status()); assertEquals(10, updated.progress()); assertNotNull(updated.actualStartTime()); assertEquals(java.time.LocalDate.now().toString(), updated.startDate()); }
            case "updateProgress" -> { assertEquals("in_progress", updated.status()); assertEquals(50, updated.progress()); }
            case "submitReview" -> { assertEquals("review", updated.status()); assertEquals(100, updated.progress()); }
            case "approve" -> { assertEquals("done", updated.status()); assertNotNull(updated.completedAt()); }
            case "reject" -> { assertEquals("in_progress", updated.status()); assertEquals(80, updated.progress()); assertEquals("repair", updated.returnReason()); }
        }
    }
    @ParameterizedTest @ValueSource(strings = {"null", "0", "100", "-1", "1.5", "\"50\"", "2147483648"})
    void progressMustBeIntegerOneThroughNinetyNine(String progress) {
        Task t = workBy103(); denied(WORKSPACE_INVALID_PROGRESS,
                () -> service.transitionTask(new Transition(t.id(), "updateProgress", json("{\"progress\":" + progress + "}"))));
    }
    @ParameterizedTest @ValueSource(ints = {1, 99})
    void progressAcceptsBounds(int progress) {
        Task t = workBy103(); assertEquals(progress, service.transitionTask(new Transition(t.id(), "updateProgress", json("{\"progress\":" + progress + "}"))).progress());
    }
    @Test void startPreservesHigherProgressAndExistingDate() {
        Task t = create(1L, "todo"); patch(t, "\"startDate\":\"2026-01-01\"");
        tasks.updateById(new PmsWorkItemDO().setId(t.id()).setProgress(42));
        Task started = action(t, "start"); assertEquals(42, started.progress()); assertEquals("2026-01-01", started.startDate());
    }
    @Test void datesValidateOnCreateAndPartialUpdateAndStayLockedAfterStart() {
        TaskCreate r = req(); r.setStartDate("2026-12-10"); r.setDueDate("2026-12-01");
        denied(WORKSPACE_INVALID_DATE_RANGE, () -> service.createTask(r));
        Task t = create(1L, "todo"); patch(t, "\"startDate\":\"2026-12-01\",\"dueDate\":\"2026-12-10\"");
        denied(WORKSPACE_INVALID_DATE_RANGE, () -> patch(t, "\"dueDate\":\"2026-11-30\""));
        denied(WORKSPACE_INVALID_DATE_RANGE, () -> patch(t, "\"startDate\":\"2026-12-11\""));
        action(t, "start"); assertNotNull(patch(t, "\"startDate\":\"2026-12-01\""));
        denied(WORKSPACE_START_DATE_LOCKED, () -> patch(t, "\"startDate\":null"));
        state(t, "todo"); denied(WORKSPACE_START_DATE_LOCKED, () -> patch(t, "\"startDate\":\"2026-12-02\""));
    }
    @ParameterizedTest @ValueSource(strings = {"isMilestone", "requiresApprovalFlag"})
    void clearingApprovalFlagsRequiresManager(String flag) {
        login(103); Task parent = create(103L, "todo");
        Task step = service.createSubtask(new SubtaskCreate(parent.id(), "gate", 103L, flag.equals("isMilestone"), flag.equals("requiresApprovalFlag")));
        denied(WORKSPACE_APPROVAL_FLAG_MANAGER_ONLY, () -> patch(step, "\"" + flag + "\":false"));
        login(1); assertNotNull(patch(step, "\"" + flag + "\":false"));
    }
    @Test void approvalRoutingCannotFlipWithChildrenAndPersonalDeleteCannotOrphanChildren() {
        Task parent = create(1L, "todo"), workflow = child(parent, 1, true), leaf = child(workflow, 1, true);
        denied(WORKSPACE_ROUTING_LOCKED, () -> patch(workflow, "\"requiresApprovalFlag\":false"));
        service.recycleTask(leaf.id()); assertNotNull(patch(workflow, "\"requiresApprovalFlag\":false"));
        Task personal = child(parent, 1, false);
        tasks.updateById(new PmsWorkItemDO().setId(leaf.id()).setParentId(personal.id()));
        denied(WORKSPACE_ROUTING_LOCKED, () -> service.deleteSubtask(personal.id())); assertNotNull(tasks.selectById(leaf.id()));
    }
    @Test void adoptionOnlyClaimsUnassignedOpenActiveDirectChildren() {
        TaskCreate r = req(); r.setSubtasks(List.of(json("\"open\""), json("\"done\""), json("\"archived\""), json("{\"title\":\"claimed\",\"assigneeId\":100}")));
        TaskCreated created = service.createTask(r); Task open = created.subtasks().get(0), done = created.subtasks().get(1), archived = created.subtasks().get(2), claimed = created.subtasks().get(3);
        state(done, "done"); tasks.updateById(new PmsWorkItemDO().setId(archived.id()).setArchivedOwnerId(1L));
        patch(created.task(), "\"assigneeId\":103");
        assertEquals(103L, tasks.selectById(open.id()).getAssigneeUserId()); assertNull(tasks.selectById(done.id()).getAssigneeUserId());
        assertNull(tasks.selectById(archived.id()).getAssigneeUserId()); assertEquals(100L, tasks.selectById(claimed.id()).getAssigneeUserId());
        assertEquals("backlog", service.getProjectDetail(project.id()).tasks().stream().filter(t -> t.id().equals(open.id())).findFirst().orElseThrow().status());
    }
    @Test void commentGuardsRejectBlankForeignParentAndArchivedSteps() {
        Task parent = create(1L, "todo"), other = create(1L, "todo"), step = child(parent, 1, false);
        Comment comment = service.createComment(new CommentCreate(parent.id(), null, "root"));
        denied(WORKSPACE_COMMENT_REQUIRED, () -> service.createComment(new CommentCreate(parent.id(), null, "  ")));
        denied(WORKSPACE_COMMENT_NOT_FOUND, () -> service.createComment(new CommentCreate(other.id(), comment.id(), "reply")));
        denied(WORKSPACE_COMMENT_NOT_FOUND, () -> service.createComment(new CommentCreate(parent.id(), Long.MAX_VALUE, "reply")));
        tasks.updateById(new PmsWorkItemDO().setId(step.id()).setArchivedOwnerId(1L));
        denied(WORKSPACE_ARCHIVED_SUBTASK, () -> service.createComment(new CommentCreate(step.id(), null, "archived")));
    }
    @ParameterizedTest @ValueSource(strings = {"backlog", "todo", "in_progress", "review", "done"})
    void personalToggleRequiresOpenParent(String status) {
        Task parent = create(1L, "todo"), step = child(parent, 1, false); state(parent, status);
        if (Set.of("todo", "in_progress").contains(status)) {
            Task done = service.toggleSubtask(new Toggle(step.id(), true)); assertEquals("done", done.status()); assertEquals(100, done.progress());
            assertEquals("todo", service.toggleSubtask(new Toggle(step.id(), false)).status());
        } else denied(WORKSPACE_SUBTASKS_LOCKED, () -> service.toggleSubtask(new Toggle(step.id(), true)));
    }
    @Test void todoCreationRequiresSelfAssignmentAndCreateTimeChildrenRespectCap() {
        TaskCreate r = req(); r.setStatus("todo"); r.setAssigneeId(103L);
        denied(WORKSPACE_SELF_ASSIGN_TODO, () -> service.createTask(r)); r.setAssigneeId(null);
        denied(WORKSPACE_SELF_ASSIGN_TODO, () -> service.createTask(r)); r.setAssigneeId(1L);
        r.setSubtasks(java.util.stream.IntStream.range(0, 101).mapToObj(i -> json("\"step\"")).toList());
        denied(WORKSPACE_SUBTASK_LIMIT_REACHED, () -> service.createTask(r));
    }
    @Test void updatingFileLinksKeepsOwnLinkButRejectsAnotherTasksLink() {
        FileDO f = FileDO.builder().id(77L).url("http://files/unique.pdf").name("Report.pdf").type("application/pdf").size(42L).build();
        when(files.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(List.of(f));
        Task first = create(1L, "todo"), second = create(1L, "todo");
        assertEquals(List.of(f.getUrl()), patch(first, "\"fileUrls\":[\"" + f.getUrl() + "\"]").fileUrls());
        assertNotNull(patch(first, "\"fileUrls\":[\"" + f.getUrl() + "\"]"));
        denied(WORKSPACE_FILE_ALREADY_LINKED, () -> patch(second, "\"fileUrls\":[\"" + f.getUrl() + "\"]"));
    }
    @Test void invalidInputCannotPartiallyCreateTasks() {
        TaskCreate r = req(); r.setSubtasks(List.of(json("{}"))); denied(WORKSPACE_INVALID_SUBTASKS, () -> service.createTask(r)); assertEquals(0, tasks.selectCount());
        r.setSubtasks(List.of()); r.setPriority("bogus"); denied(WORKSPACE_INVALID_PRIORITY, () -> service.createTask(r));
    }
    @Test void ancestorsExposeCompleteRootToParentChainEvenWhenDirectParentIsHiddenAfterReassignment() {
        Task root = create(1L, "todo");
        Task mid = service.createSubtask(new SubtaskCreate(root.id(), "Sub 3", 103L, false, true));
        login(103); action(mid, "accept");
        Task leaf = service.createSubtask(new SubtaskCreate(mid.id(), "Grandchild 1", 103L, true, true));
        login(1); patch(mid, "\"assigneeId\":100");
        // 103 no longer owns mid (created by 1, now assigned to 100), yet leaf still carries full ancestors with updated assignee.
        login(103); TaskQuery q = new TaskQuery(); q.setProjectId(project.id()); q.setTopOnly(false);
        List<Task> visible = service.getTaskList(q);
        assertTrue(visible.stream().noneMatch(t -> t.id().equals(mid.id())));
        Task seenLeaf = visible.stream().filter(t -> t.id().equals(leaf.id())).findFirst().orElseThrow();
        assertEquals(List.of(
                new Ancestor(root.id(), root.code(), root.title(), 1L),
                new Ancestor(mid.id(), mid.code(), "Sub 3", 100L)
        ), seenLeaf.ancestors());
        assertEquals(List.of(), visible.stream().filter(t -> t.id().equals(root.id())).findFirst().orElseThrow().ancestors());
    }
}

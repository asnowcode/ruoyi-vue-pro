package cn.iocoder.yudao.module.pms.service.pm.workspace;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper;
import cn.iocoder.yudao.module.pms.controller.admin.pm.workspace.vo.PmsTaskWorkspaceVO.*;
import cn.iocoder.yudao.module.pms.dal.dataobject.pm.project.*;
import cn.iocoder.yudao.module.pms.dal.dataobject.pm.workitem.*;
import cn.iocoder.yudao.module.pms.dal.dataobject.pm.workspace.PmsTaskDraftDO;
import cn.iocoder.yudao.module.pms.dal.mysql.pm.project.*;
import cn.iocoder.yudao.module.pms.dal.mysql.pm.workitem.*;
import cn.iocoder.yudao.module.pms.dal.mysql.pm.workspace.PmsTaskDraftMapper;
import cn.iocoder.yudao.module.pms.enums.pm.project.PmsProjectHealthStatusEnum;
import cn.iocoder.yudao.module.pms.enums.pm.workitem.PmsTaskWorkspaceStatusEnum;
import cn.iocoder.yudao.module.pms.enums.pm.workitem.PmsWorkItemLifecycleStatusEnum;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

import java.time.*;
import java.util.*;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;
import static cn.iocoder.yudao.module.pms.enums.ErrorCodeConstants.*;

@Service
@Transactional(rollbackFor = Exception.class)
public class PmsTaskWorkspaceServiceImpl implements PmsTaskWorkspaceService {
    @Resource private PmsProjectMapper projects;
    @Resource private PmsProjectMemberMapper members;
    @Resource private PmsProjectFavoriteMapper favorites;
    @Resource private PmsWorkItemMapper tasks;
    @Resource private PmsWorkItemStatusMapper statuses;
    @Resource private PmsWorkItemMemberMapper collaborators;
    @Resource private PmsWorkItemActivityMapper activities;
    @Resource private PmsWorkItemCommentMapper comments;
    @Resource private PmsWorkItemLabelMapper labels;
    @Resource private PmsTaskDraftMapper drafts;
    @Resource private AdminUserApi users;
    @Resource private DeptApi depts;
    @Resource private PermissionApi permissionApi;
    @Resource private FileMapper files;

    // TODO: Read the depth limit from infra_config key pms.task.max_depth.
    private static final int MAX_DEPTH = 10, MAX_CHILDREN = 100;
    private static final Map<String, Integer> PRIORITIES = Map.of("low", 1, "medium", 2, "high", 3, "urgent", 4);
    private record Rule(String from, String to, boolean reviewer, String activity, Consumer<PmsWorkItemDO> effect) {}
    private static final Map<String, Rule> TRANSITIONS = Map.of(
            "accept", new Rule("backlog", "todo", false, "accepted", t -> t.setAcceptedAt(LocalDateTime.now())),
            "start", new Rule("todo", "in_progress", false, "started", t -> {
                if (t.getActualStartTime() == null) t.setActualStartTime(LocalDateTime.now());
                if (t.getStartTime() == null) t.setStartTime(LocalDate.now().atStartOfDay());
                t.setProgress(Math.max(n(t.getProgress()), 10));
            }),
            "updateProgress", new Rule("in_progress", "in_progress", false, "progress_updated", t -> {}),
            "submitReview", new Rule("in_progress", "review", false, "submitted", t -> t.setProgress(100)),
            "approve", new Rule("review", "done", true, "approved", t -> t.setCompletedAt(LocalDateTime.now())),
            "reject", new Rule("review", "in_progress", true, "rejected", t -> {
                t.setReturnCount(n(t.getReturnCount()) + 1); t.setProgress(80);
            }));
    private record Context(PmsProjectDO project, List<PmsProjectMemberDO> members, Long actor, boolean admin) {
        int level(Long user) {
            if (Objects.equals(owner(project), user)) return 1;
            return members.stream().filter(m -> Objects.equals(m.getUserId(), user))
                    .mapToInt(PmsProjectMemberDO::getLevel).min().orElse(99);
        }
        boolean lead() { return Objects.equals(actor, project.getLeadUserId()); }
        boolean writer() { return admin || lead() || level(actor) <= 3; }
        boolean manager() { return admin || lead() || level(actor) <= 2; }
        boolean member() { return admin || lead() || level(actor) <= 4; }
        boolean assignable(Long user) { return user == null || Objects.equals(user, project.getLeadUserId()) || level(user) <= 3; }
    }
    private static void check(boolean condition, ErrorCode error) { if (!condition) throw exception(error); }
    private static int n(Integer value) { return value == null ? 0 : value; }
    private static String str(String value) { return value == null ? "" : value; }
    private static <T> List<T> list(List<T> values) { return values == null ? List.of() : values; }
    private static Long owner(PmsProjectDO p) { return numericId(p.getCreator()); }
    private static Long creator(PmsWorkItemDO t) { return numericId(t.getCreator()); }
    private static Long numericId(String value) {
        try { return Long.valueOf(value); } catch (RuntimeException e) { return 0L; }
    }
    private static String iso(LocalDateTime value) { return value == null ? null : value.atZone(ZoneId.systemDefault()).toInstant().toString(); }
    private static String date(LocalDateTime value) { return value == null ? null : value.toLocalDate().toString(); }
    private static LocalDateTime parseDate(String value) {
        if (value == null || value.isEmpty()) return null;
        try { return LocalDate.parse(value.substring(0, 10)).atStartOfDay(); }
        catch (RuntimeException e) { throw exception(WORKSPACE_INVALID_DATE_RANGE); }
    }
    private static void dateRange(LocalDateTime start, LocalDateTime end) {
        check(start == null || end == null || !end.isBefore(start), WORKSPACE_INVALID_DATE_RANGE);
    }
    private Context context(Long id, boolean lock) {
        check(getLoginUserId() != null, WORKSPACE_FORBIDDEN);
        PmsProjectDO p = projects.selectOne(new LambdaQueryWrapperX<PmsProjectDO>().eq(PmsProjectDO::getId, id)
                .last(lock ? "FOR UPDATE" : ""));
        check(p != null && p.getCode() != null && p.getRecycleTime() == null, WORKSPACE_PROJECT_NOT_FOUND);
        List<PmsProjectMemberDO> ms = members.selectList(PmsProjectMemberDO::getProjectId, id);
        Context c = new Context(p, ms, getLoginUserId(), permissionApi.hasAnyRoles(getLoginUserId(), "super_admin"));
        check(c.member() || Boolean.TRUE.equals(p.getOpenStatus()), WORKSPACE_FORBIDDEN);
        return c;
    }
    private PmsWorkItemDO task(Long id) {
        PmsWorkItemDO t = tasks.selectById(id);
        check(t != null && Integer.valueOf(3).equals(t.getType()) && Integer.valueOf(1).equals(t.getLifecycleStatus()), WORKSPACE_TASK_NOT_FOUND);
        return t;
    }
    private List<PmsWorkItemDO> projectTasks(Long projectId) {
        return tasks.selectList(new LambdaQueryWrapperX<PmsWorkItemDO>().eq(PmsWorkItemDO::getProjectId, projectId)
                .eq(PmsWorkItemDO::getType, 3).eq(PmsWorkItemDO::getLifecycleStatus, 1).orderByDesc(PmsWorkItemDO::getId));
    }
    private String state(PmsWorkItemDO t) {
        PmsWorkItemStatusDO status = statuses.selectById(t.getStatusId());
        check(status != null && PmsTaskWorkspaceStatusEnum.isWorkspaceCode(status.getSystemCode()), WORKSPACE_INVALID_STATE);
        return status.getSystemCode().toLowerCase(Locale.ROOT);
    }
    private void setState(PmsWorkItemDO t, String state) {
        PmsWorkItemStatusDO s = statuses.selectOne(new LambdaQueryWrapperX<PmsWorkItemStatusDO>()
                .eq(PmsWorkItemStatusDO::getProjectId, t.getProjectId()).eq(PmsWorkItemStatusDO::getWorkItemType, 3)
                .eq(PmsWorkItemStatusDO::getSystemCode, state.toUpperCase(Locale.ROOT)));
        check(s != null, WORKSPACE_INVALID_STATE);
        t.setStatusId(s.getId()); t.setStatus(s.getStatusType());
    }
    private static boolean approval(PmsWorkItemDO t) {
        return t.getParentId() == null || Boolean.TRUE.equals(t.getIsMilestone()) || Boolean.TRUE.equals(t.getRequiresApproval())
                || (t.getAssigneeUserId() != null && !Objects.equals(t.getAssigneeUserId(), creator(t)));
    }
    private static boolean active(PmsWorkItemDO t) { return t.getArchivedOwnerId() == null; }
    private static List<PmsWorkItemDO> children(List<PmsWorkItemDO> all, Long id) {
        return all.stream().filter(t -> Objects.equals(t.getParentId(), id) && active(t)).toList();
    }
    private boolean open(PmsWorkItemDO t) { return t != null && Set.of("todo", "in_progress").contains(state(t)); }
    private boolean personalEditable(PmsWorkItemDO t, Context c) {
        return active(t) && !approval(t) && Objects.equals(creator(t), c.actor) && c.writer()
                && t.getParentId() != null && open(tasks.selectById(t.getParentId()));
    }
    private boolean editable(PmsWorkItemDO t, Context c) {
        return active(t) && (approval(t) ? c.manager() || (Objects.equals(creator(t), c.actor) && c.writer()) : personalEditable(t, c));
    }
    private boolean uploadable(PmsWorkItemDO t, Context c) {
        return active(t) && (editable(t, c) || (Objects.equals(t.getAssigneeUserId(), c.actor) && c.writer() && open(t)));
    }
    private boolean visible(PmsWorkItemDO t, Context c, List<PmsWorkItemDO> all, Set<Long> subordinateIds) {
        if (!active(t) && !Objects.equals(t.getArchivedOwnerId(), c.actor)) return false;
        if (t.getParentId() == null || c.manager() || Objects.equals(creator(t), c.actor) || Objects.equals(t.getAssigneeUserId(), c.actor)) return true;
        return all.stream().anyMatch(p -> Objects.equals(p.getId(), t.getParentId()) && Objects.equals(p.getAssigneeUserId(), c.actor))
                || subordinateIds.contains(t.getAssigneeUserId());
    }
    private Set<Long> subordinates(Long actor) {
        return list(users.getUserListBySubordinate(actor)).stream().map(u -> u.getId()).collect(Collectors.toSet());
    }
    private void view(PmsWorkItemDO t, Context c) {
        check(visible(t, c, projectTasks(c.project.getId()), subordinates(c.actor)), WORKSPACE_FORBIDDEN);
    }
    private int depth(PmsWorkItemDO t) {
        Set<Long> seen = new HashSet<>();
        for (int depth = 1; t != null && depth <= MAX_DEPTH; depth++) {
            if (!seen.add(t.getId())) return Integer.MAX_VALUE;
            if (t.getParentId() == null) return depth;
            t = tasks.selectById(t.getParentId());
        }
        return Integer.MAX_VALUE;
    }
    private void save(PmsWorkItemDO t) {
        t.setUpdateTime(LocalDateTime.now()); tasks.updateById(t);
        // MyBatis ignores null entity fields; explicitly clear nullable workflow values.
        tasks.update(null, new LambdaUpdateWrapper<PmsWorkItemDO>().eq(PmsWorkItemDO::getId, t.getId())
                .set(PmsWorkItemDO::getAssigneeUserId, t.getAssigneeUserId()).set(PmsWorkItemDO::getAcceptedAt, t.getAcceptedAt())
                .set(PmsWorkItemDO::getCompletedAt, t.getCompletedAt()).set(PmsWorkItemDO::getStartTime, t.getStartTime())
                .set(PmsWorkItemDO::getEndTime, t.getEndTime()));
    }
    private void recalculate(Long parentId) {
        Set<Long> seen = new HashSet<>();
        while (parentId != null && seen.add(parentId)) {
            PmsWorkItemDO p = task(parentId); List<PmsWorkItemDO> cs = children(projectTasks(p.getProjectId()), parentId);
            if (cs.isEmpty()) {
                p.setProgress(switch (state(p)) {
                    case "backlog", "todo" -> 0;
                    case "in_progress" -> n(p.getProgress()) <= 0 ? 10 : Math.min(99, n(p.getProgress()));
                    default -> 100;
                });
            } else {
                boolean allDone = cs.stream().allMatch(c -> "done".equals(state(c)));
                int average = (int) Math.round(cs.stream().mapToInt(c -> "done".equals(state(c)) ? 100 : Math.max(0, Math.min(100, n(c.getProgress())))).average().orElse(0));
                p.setProgress(allDone ? 100 : Math.min(99, average));
            }
            save(p); parentId = p.getParentId();
        }
    }
    private static Map<Long, PmsWorkItemDO> indexById(List<PmsWorkItemDO> all) {
        return all.stream().collect(Collectors.toMap(PmsWorkItemDO::getId, x -> x, (a, b) -> a));
    }
    private List<Ancestor> ancestors(PmsWorkItemDO t, Map<Long, PmsWorkItemDO> byId, PmsProjectDO p) {
        if (t.getParentId() == null) return List.of();
        LinkedList<Ancestor> chain = new LinkedList<>(); Set<Long> seen = new HashSet<>(Set.of(t.getId()));
        for (Long id = t.getParentId(); id != null && chain.size() < MAX_DEPTH && seen.add(id); ) {
            PmsWorkItemDO cur = byId.get(id); if (cur == null) break;
            chain.addFirst(new Ancestor(cur.getId(), p.getCode() + "-" + cur.getSerialNumber(), cur.getName(), cur.getAssigneeUserId()));
            id = cur.getParentId();
        }
        return chain;
    }
    private Task taskVO(PmsWorkItemDO t, List<PmsWorkItemDO> all, Map<Long, PmsWorkItemDO> byId, PmsProjectDO p) {
        List<PmsWorkItemDO> cs = children(all, t.getId());
        int done = (int) cs.stream().filter(c -> "done".equals(state(c))).count();
        // Child writes already roll up progress; reads must preserve workflow effects such as reject=80.
        int progress = n(t.getProgress());
        return new Task(t.getId(), t.getProjectId(), t.getParentId(), p.getCode() + "-" + t.getSerialNumber(), t.getName(), str(t.getDescription()),
                state(t), PRIORITIES.entrySet().stream().filter(e -> e.getValue().equals(t.getPriority())).map(Map.Entry::getKey).findFirst().orElse("low"),
                creator(t), t.getAssigneeUserId(), iso(t.getAcceptedAt()), date(t.getStartTime()), date(t.getEndTime()), iso(t.getCompletedAt()), progress,
                n(t.getReturnCount()), t.getReturnReason(), list(t.getLabelIds()), list(t.getFileUrls()),
                collaborators.selectList(PmsWorkItemMemberDO::getWorkItemId, t.getId()).stream().map(PmsWorkItemMemberDO::getUserId).toList(),
                iso(t.getActualStartTime()), Boolean.TRUE.equals(t.getIsMilestone()), Boolean.TRUE.equals(t.getRequiresApproval()), t.getArchivedOwnerId(),
                cs.size(), done, iso(t.getUpdateTime()), ancestors(t, byId, p));
    }
    private Task result(PmsWorkItemDO t, Context c) {
        List<PmsWorkItemDO> all = projectTasks(t.getProjectId());
        return taskVO(t, all, indexById(all), c.project);
    }
    private Project projectVO(Context c) {
        PmsProjectDO p = c.project;
        String deptName = p.getDeptId() == null || depts.getDept(p.getDeptId()) == null ? null : depts.getDept(p.getDeptId()).getName();
        return new Project(p.getId(), p.getCode(), p.getName(), str(p.getDescription()), PmsProjectHealthStatusEnum.toValue(p.getHealthStatus()),
                p.getIcon(), p.getColor(), p.getDeptId(), deptName, owner(p), p.getLeadUserId(), date(p.getStartTime()), date(p.getEndTime()),
                c.members.stream().map(m -> new Member(m.getUserId(), m.getLevel())).toList(),
                favorites.selectCount(new LambdaQueryWrapperX<PmsProjectFavoriteDO>().eq(PmsProjectFavoriteDO::getProjectId, p.getId()).eq(PmsProjectFavoriteDO::getUserId, c.actor)) > 0,
                iso(p.getUpdateTime()));
    }
    private void activity(Context c, PmsWorkItemDO t, String code, Map<String, Object> params) {
        PmsWorkItemActivityDO a = new PmsWorkItemActivityDO();
        a.setProjectId(c.project.getId()); a.setWorkItemId(t == null ? null : t.getId()); a.setOperatorUserId(c.actor);
        a.setActionCode(code); a.setActionParams(JsonUtils.toJsonString(params)); a.setContent(activityText(code));
        activities.insert(a); c.project.setUpdateTime(LocalDateTime.now()); projects.updateById(c.project);
    }
    private static String activityText(String code) {
        return switch (code) {
            case "project_created" -> "创建了项目"; case "members_updated" -> "更新了项目成员"; case "project_updated" -> "更新了项目";
            case "task_created" -> "创建了任务"; case "task_updated" -> "更新了任务"; case "task_deleted" -> "删除了任务"; case "accepted" -> "签收了任务";
            case "started" -> "开始了任务"; case "progress_updated" -> "更新了进度"; case "submitted" -> "提交了验收";
            case "approved" -> "验收通过"; case "rejected" -> "退回了任务"; case "subtask_created" -> "创建了子任务";
            case "subtask_deleted" -> "删除了子任务"; case "subtask_toggled" -> "更新了子任务"; case "comment_added" -> "添加了评论";
            case "file_added" -> "添加了附件"; case "file_removed" -> "移除了附件"; default -> code;
        };
    }
    private Long managerId(Long userId, Long deptId) {
        if (deptId == null) return null;
        DeptRespDTO dept = depts.getDept(deptId);
        if (dept == null) return null;
        if (dept.getLeaderUserId() != null && !Objects.equals(dept.getLeaderUserId(), userId)) return dept.getLeaderUserId();
        return list(depts.getParentDeptList(deptId)).stream().map(DeptRespDTO::getLeaderUserId)
                .filter(id -> id != null && !Objects.equals(id, userId)).findFirst().orElse(null);
    }
    @Override public List<User> listUsers() {
        check(getLoginUserId() != null, WORKSPACE_FORBIDDEN);
        return list(users.getUserListByStatus(CommonStatusEnum.ENABLE.getStatus())).stream()
                .map(u -> new User(u.getId(), u.getNickname(), u.getAvatar(), u.getDeptId(), managerId(u.getId(), u.getDeptId()))).toList();
    }
    @Override public List<Project> listProjects(String keyword, String status) {
        Long actor = getLoginUserId(); check(actor != null, WORKSPACE_FORBIDDEN);
        boolean admin = permissionApi.hasAnyRoles(actor, "super_admin");
        Map<Long, List<PmsProjectMemberDO>> byProject = members.selectList().stream().collect(Collectors.groupingBy(PmsProjectMemberDO::getProjectId));
        return projects.selectList(new LambdaQueryWrapperX<PmsProjectDO>()
                        .isNotNull(PmsProjectDO::getCode).isNull(PmsProjectDO::getRecycleTime).orderByDesc(PmsProjectDO::getUpdateTime)).stream()
                .filter(p -> keyword == null || keyword.isBlank() || (p.getCode() + " " + p.getName()).toLowerCase(Locale.ROOT).contains(keyword.trim().toLowerCase(Locale.ROOT)))
                .map(p -> new Context(p, byProject.getOrDefault(p.getId(), List.of()), actor, admin))
                .filter(c -> c.member() || Boolean.TRUE.equals(c.project.getOpenStatus()))
                .filter(c -> status == null || status.isEmpty() || status.equals(PmsProjectHealthStatusEnum.toValue(c.project.getHealthStatus())))
                .map(this::projectVO).toList();
    }
    @Override public ProjectDetail getProjectDetail(Long id) {
        Context c = context(id, false); TaskQuery q = new TaskQuery(); q.setProjectId(id);
        return new ProjectDetail(projectVO(c), getTaskList(q));
    }
    private void validateProject(ProjectSave r) {
        check(r.getName() != null && !r.getName().isBlank() && r.getName().trim().length() <= 50, WORKSPACE_PROJECT_NAME_REQUIRED);
        check(r.getLeadId() != null && users.getUser(r.getLeadId()) != null, WORKSPACE_USER_NOT_FOUND);
        check(r.getDeptId() == null || depts.getDept(r.getDeptId()) != null, WORKSPACE_DEPT_NOT_FOUND);
        dateRange(parseDate(r.getStartDate()), parseDate(r.getDueDate()));
    }
    private void projectFields(PmsProjectDO p, ProjectSave r) {
        p.setName(r.getName().trim()); p.setDescription(str(r.getDescription()).trim()); p.setIcon(r.getIcon()); p.setColor(r.getColor());
        p.setDeptId(r.getDeptId()); p.setLeadUserId(r.getLeadId()); p.setStartTime(parseDate(r.getStartDate())); p.setEndTime(parseDate(r.getDueDate()));
    }
    private void insertMember(Long projectId, Long userId, int level) {
        PmsProjectMemberDO m = new PmsProjectMemberDO(); m.setProjectId(projectId); m.setUserId(userId); m.setLevel(level); members.insert(m);
    }
    private void ensureLead(PmsProjectDO p) {
        if (Objects.equals(owner(p), p.getLeadUserId())) return;
        PmsProjectMemberDO m = members.selectOne(new LambdaQueryWrapperX<PmsProjectMemberDO>().eq(PmsProjectMemberDO::getProjectId, p.getId()).eq(PmsProjectMemberDO::getUserId, p.getLeadUserId()));
        if (m == null) insertMember(p.getId(), p.getLeadUserId(), 2);
        else if (m.getLevel() > 2) { m.setLevel(2); members.updateById(m); }
    }
    private void validateMembers(List<Member> requested, Long owner, boolean initial) {
        check(requested != null, WORKSPACE_INVALID_MEMBERS);
        Set<Long> seen = new HashSet<>();
        for (Member m : requested) {
            check(m != null && m.userId() != null && !Objects.equals(owner, m.userId()) && m.level() != null && m.level() >= 2 && m.level() <= 4,
                    initial ? WORKSPACE_INVALID_MEMBERS : WORKSPACE_OWNER_PROTECTED);
            check(seen.add(m.userId()), WORKSPACE_DUPLICATE_MEMBER);
            check(users.getUser(m.userId()) != null, WORKSPACE_USER_NOT_FOUND);
        }
    }
    @Override public Project createProject(ProjectSave r) {
        Long actor = getLoginUserId(); check(actor != null && users.getUser(actor) != null, WORKSPACE_USER_NOT_FOUND);
        validateProject(r); validateMembers(r.getInitialMembers(), actor, true);
        PmsProjectDO p = new PmsProjectDO(); projectFields(p, r); p.setType(1); p.setLevel(3); p.setStatus(1); p.setHealthStatus(1);
        p.setOpenStatus(false); p.setCreator(actor.toString()); p.setSort(0); projects.insert(p);
        p.setCode("PRJ" + Long.toString(p.getId(), 36).toUpperCase(Locale.ROOT)); projects.updateById(p); insertMember(p.getId(), actor, 1);
        for (Member m : r.getInitialMembers()) insertMember(p.getId(), m.userId(), m.level());
        ensureLead(p);
        for (PmsTaskWorkspaceStatusEnum s : PmsTaskWorkspaceStatusEnum.values()) {
            PmsWorkItemStatusDO row = new PmsWorkItemStatusDO(); row.setProjectId(p.getId()); row.setWorkItemType(3); row.setName(s.getValue());
            row.setSystemCode(s.getSystemCode()); row.setStatusType(s.getStatusType()); row.setDefaultStatus(s == PmsTaskWorkspaceStatusEnum.BACKLOG);
            row.setSort(s.ordinal()); statuses.insert(row);
        }
        Context c = context(p.getId(), false); activity(c, null, "project_created", Map.of("name", p.getName())); return projectVO(c);
    }
    @Override public Project updateProject(ProjectSave r) {
        check(r.getId() != null, WORKSPACE_PROJECT_NOT_FOUND); Context c = context(r.getId(), true); check(c.manager(), WORKSPACE_FORBIDDEN);
        validateProject(r); PmsProjectHealthStatusEnum health = PmsProjectHealthStatusEnum.fromValue(r.getStatus()); check(health != null, WORKSPACE_INVALID_STATE);
        projectFields(c.project, r); c.project.setHealthStatus(health.getStatus()); projects.updateById(c.project);
        projects.update(null, new LambdaUpdateWrapper<PmsProjectDO>().eq(PmsProjectDO::getId, r.getId()).set(PmsProjectDO::getDeptId, r.getDeptId())
                .set(PmsProjectDO::getStartTime, c.project.getStartTime()).set(PmsProjectDO::getEndTime, c.project.getEndTime()));
        ensureLead(c.project); c = context(r.getId(), false); activity(c, null, "project_updated", Map.of()); return projectVO(c);
    }
    @Override public Project toggleProjectPin(Long id) {
        Context c = context(id, true); check(c.member(), WORKSPACE_FORBIDDEN);
        PmsProjectFavoriteDO f = favorites.selectOne(new LambdaQueryWrapperX<PmsProjectFavoriteDO>().eq(PmsProjectFavoriteDO::getProjectId, id).eq(PmsProjectFavoriteDO::getUserId, c.actor));
        if (f == null) { f = new PmsProjectFavoriteDO(); f.setProjectId(id); f.setUserId(c.actor); favorites.insert(f); }
        else favorites.deleteById(f.getId());
        return projectVO(c);
    }
    @Override public Project saveProjectMembers(MembersSave r) {
        Context c = context(r.projectId(), true); check(c.manager(), WORKSPACE_FORBIDDEN); validateMembers(r.members(), owner(c.project), false);
        members.delete(new LambdaQueryWrapperX<PmsProjectMemberDO>().eq(PmsProjectMemberDO::getProjectId, r.projectId()).ne(PmsProjectMemberDO::getUserId, owner(c.project)));
        for (Member m : r.members()) insertMember(r.projectId(), m.userId(), m.level());
        ensureLead(c.project);
        c = new Context(c.project, members.selectList(PmsProjectMemberDO::getProjectId, r.projectId()), c.actor, c.admin);
        activity(c, null, "members_updated", Map.of()); return projectVO(c);
    }
    @Override public List<Task> getTaskList(TaskQuery q) {
        List<Project> ps;
        if (q.getProjectId() != null) ps = List.of(projectVO(context(q.getProjectId(), false)));
        else ps = listProjects(null, null);
        Set<Long> subordinateIds = subordinates(getLoginUserId()); List<Task> result = new ArrayList<>();
        for (Project p : ps) {
            Context c = context(p.id(), false); List<PmsWorkItemDO> all = projectTasks(p.id()); Map<Long, PmsWorkItemDO> byId = indexById(all);
            for (PmsWorkItemDO t : all) {
                if (!visible(t, c, all, subordinateIds) || (Boolean.TRUE.equals(q.getTopOnly()) && t.getParentId() != null)) continue;
                if (q.getAssigneeId() != null && !Objects.equals(t.getAssigneeUserId(), q.getAssigneeId())) continue;
                if (q.getCreatorId() != null && !Objects.equals(creator(t), q.getCreatorId())) continue;
                if (q.getStatus() != null && !q.getStatus().equals(state(t))) continue;
                String code = p.code() + "-" + t.getSerialNumber();
                if (q.getKeyword() != null && !q.getKeyword().isBlank() && !(t.getName() + code).toLowerCase(Locale.ROOT).contains(q.getKeyword().trim().toLowerCase(Locale.ROOT))) continue;
                result.add(taskVO(t, all, byId, c.project));
            }
        }
        return result;
    }
    private void validateFields(String title, String priority, List<Long> labelIds, List<String> urls, Long taskId) {
        check(title != null && !title.isBlank() && title.trim().length() <= 100, WORKSPACE_TITLE_REQUIRED);
        check(priority != null && PRIORITIES.containsKey(priority), WORKSPACE_INVALID_PRIORITY);
        check(labelIds != null && labelIds.stream().allMatch(id -> id != null && labels.selectById(id) != null), WORKSPACE_INVALID_LABEL);
        check(urls != null && urls.stream().allMatch(u -> u != null && !u.isBlank()), WORKSPACE_FILE_NOT_FOUND);
        if (!urls.isEmpty()) {
            Set<String> found = fileMetadata(urls).keySet(); check(found.containsAll(urls), WORKSPACE_FILE_NOT_FOUND);
            check(tasks.selectList(PmsWorkItemDO::getLifecycleStatus, 1).stream().filter(t -> !Objects.equals(t.getId(), taskId)).noneMatch(t -> list(t.getFileUrls()).stream().anyMatch(urls::contains)), WORKSPACE_FILE_ALREADY_LINKED);
        }
    }
    private PmsWorkItemDO newTask(Context c, PmsWorkItemDO parent, String title, Long assignee, boolean milestone, boolean flag) {
        PmsWorkItemDO t = new PmsWorkItemDO(); t.setProjectId(c.project.getId()); t.setParentId(parent == null ? null : parent.getId());
        t.setName(title.trim()); t.setDescription(""); t.setType(3); t.setPriority(parent == null ? 2 : parent.getPriority()); t.setLifecycleStatus(1);
        t.setAssigneeUserId(assignee); t.setCreator(c.actor.toString()); t.setProgress(0); t.setReturnCount(0); t.setSort(0);
        t.setIsMilestone(milestone); t.setRequiresApproval(flag || (parent != null && !Objects.equals(c.actor, parent.getAssigneeUserId())));
        t.setLabelIds(List.of()); t.setFileUrls(List.of());
        if (parent != null) { t.setStartTime(parent.getStartTime()); t.setEndTime(parent.getEndTime()); }
        Integer max = tasks.selectMaxSerialNumberByProjectId(c.project.getId()); t.setSerialNumber(max == null ? 1 : max + 1);
        return t;
    }
    private void entry(PmsWorkItemDO t, Context c) {
        boolean self = Objects.equals(t.getAssigneeUserId(), c.actor);
        setState(t, !approval(t) || self ? "todo" : "backlog"); t.setAcceptedAt(approval(t) && self ? LocalDateTime.now() : null);
    }
    private PmsWorkItemDO insertChild(Context c, PmsWorkItemDO parent, String title, Long assignee, boolean milestone, boolean flag) {
        check(c.assignable(assignee), WORKSPACE_INVALID_ASSIGNEE);
        PmsWorkItemDO t = newTask(c, parent, title, assignee, milestone, flag); entry(t, c); tasks.insert(t); return t;
    }
    @Override public TaskCreated createTask(TaskCreate r) {
        Context c = context(r.getProjectId(), true); check(c.writer(), WORKSPACE_FORBIDDEN);
        validateFields(r.getTitle(), r.getPriority(), r.getLabelIds(), r.getFileUrls(), null);
        dateRange(parseDate(r.getStartDate()), parseDate(r.getDueDate())); check(c.assignable(r.getAssigneeId()), WORKSPACE_INVALID_ASSIGNEE);
        check("backlog".equals(r.getStatus()) || ("todo".equals(r.getStatus()) && Objects.equals(c.actor, r.getAssigneeId())), WORKSPACE_SELF_ASSIGN_TODO);
        check(r.getSubtasks() != null, WORKSPACE_INVALID_SUBTASKS);
        PmsWorkItemDO t = newTask(c, null, r.getTitle(), r.getAssigneeId(), false, false);
        t.setDescription(str(r.getDescription()).trim()); t.setPriority(PRIORITIES.get(r.getPriority())); setState(t, r.getStatus());
        t.setAcceptedAt("todo".equals(r.getStatus()) ? LocalDateTime.now() : null); t.setStartTime(parseDate(r.getStartDate())); t.setEndTime(parseDate(r.getDueDate()));
        t.setLabelIds(r.getLabelIds()); t.setFileUrls(r.getFileUrls()); tasks.insert(t);
        List<PmsWorkItemDO> children = new ArrayList<>();
        for (JsonNode sub : r.getSubtasks()) {
            check(sub != null && (sub.isString() || (sub.isObject() && sub.path("title").isString())), WORKSPACE_INVALID_SUBTASKS);
            String title = sub.isString() ? sub.asString().trim() : sub.path("title").asString().trim(); if (title.isEmpty()) continue;
            check(title.length() <= 100, WORKSPACE_TITLE_REQUIRED); check(children.size() < MAX_CHILDREN, WORKSPACE_SUBTASK_LIMIT_REACHED);
            Long assignee = sub.isObject() && sub.hasNonNull("assigneeId") ? longField(sub, "assigneeId", WORKSPACE_INVALID_ASSIGNEE) : r.getAssigneeId();
            children.add(insertChild(c, t, title, assignee, sub.path("isMilestone").asBoolean(false), sub.path("requiresApprovalFlag").asBoolean(false)));
        }
        activity(c, t, "task_created", Map.of()); linkFiles(c, t, List.of());
        return new TaskCreated(result(t, c), children.stream().map(child -> result(child, c)).toList());
    }
    private static Long longField(JsonNode r, String key, ErrorCode error) {
        check(r.has(key) && r.get(key).isIntegralNumber() && r.get(key).canConvertToLong(), error); return r.get(key).longValue();
    }
    private static String textField(JsonNode r, String key, ErrorCode error) {
        check(r.has(key) && r.get(key).isString(), error); return r.get(key).asString();
    }
    private static List<Long> ids(JsonNode r, String field, ErrorCode error) {
        check(r.path(field).isArray(), error); List<Long> result = new ArrayList<>();
        for (JsonNode id : r.get(field)) { check(id.isIntegralNumber() && id.canConvertToLong(), error); result.add(id.longValue()); }
        return result;
    }
    private static List<String> urls(JsonNode r) {
        check(r.path("fileUrls").isArray(), WORKSPACE_FILE_NOT_FOUND); List<String> result = new ArrayList<>();
        for (JsonNode url : r.get("fileUrls")) { check(url.isString(), WORKSPACE_FILE_NOT_FOUND); result.add(url.asString()); } return result;
    }
    @Override public Task updateTask(JsonNode r) {
        Long id = longField(r, "id", WORKSPACE_TASK_NOT_FOUND); PmsWorkItemDO before = task(id); Context c = context(before.getProjectId(), true); PmsWorkItemDO t = task(id); view(t, c);
        Set<String> allowed = Set.of("id", "title", "description", "priority", "assigneeId", "startDate", "dueDate", "labelIds", "fileUrls", "collaboratorIds", "isMilestone", "requiresApprovalFlag");
        check(r.isObject() && r.properties().stream().allMatch(e -> allowed.contains(e.getKey())), WORKSPACE_INVALID_STATE);
        boolean filesOnly = r.properties().stream().allMatch(e -> Set.of("id", "fileUrls").contains(e.getKey()));
        check(editable(t, c) || (filesOnly && uploadable(t, c)), WORKSPACE_FORBIDDEN);
        String oldState = state(t); boolean oldApproval = approval(t); Long oldAssignee = t.getAssigneeUserId(); List<String> oldFiles = list(t.getFileUrls());
        boolean oldMilestone = Boolean.TRUE.equals(t.getIsMilestone()), oldFlag = Boolean.TRUE.equals(t.getRequiresApproval());
        if (r.has("title")) t.setName(textField(r, "title", WORKSPACE_TITLE_REQUIRED).trim());
        if (r.has("description")) t.setDescription(textField(r, "description", WORKSPACE_INVALID_STATE).trim());
        String priority = r.has("priority") ? textField(r, "priority", WORKSPACE_INVALID_PRIORITY) : PRIORITIES.entrySet().stream().filter(e -> e.getValue().equals(t.getPriority())).map(Map.Entry::getKey).findFirst().orElse("low");
        if (r.has("labelIds")) t.setLabelIds(ids(r, "labelIds", WORKSPACE_INVALID_LABEL));
        if (r.has("fileUrls")) t.setFileUrls(urls(r));
        validateFields(t.getName(), priority, r.has("labelIds") ? list(t.getLabelIds()) : List.of(), r.has("fileUrls") ? list(t.getFileUrls()) : List.of(), id); t.setPriority(PRIORITIES.get(priority));
        if (r.has("startDate")) {
            LocalDateTime next = r.get("startDate").isNull() ? null : parseDate(textField(r, "startDate", WORKSPACE_INVALID_DATE_RANGE));
            check(Objects.equals(next, t.getStartTime()) || (t.getActualStartTime() == null && Set.of("backlog", "todo").contains(oldState)), WORKSPACE_START_DATE_LOCKED); t.setStartTime(next);
        }
        if (r.has("dueDate")) t.setEndTime(r.get("dueDate").isNull() ? null : parseDate(textField(r, "dueDate", WORKSPACE_INVALID_DATE_RANGE)));
        dateRange(t.getStartTime(), t.getEndTime());
        if (r.has("assigneeId")) {
            Long next = r.get("assigneeId").isNull() ? null : longField(r, "assigneeId", WORKSPACE_INVALID_ASSIGNEE);
            check(t.getParentId() == null || next != null, WORKSPACE_INVALID_ASSIGNEE); check(c.assignable(next), WORKSPACE_INVALID_ASSIGNEE);
            if (!Objects.equals(next, oldAssignee)) {
                check(!Set.of("review", "done").contains(oldState), WORKSPACE_ASSIGNEE_LOCKED);
                check(next != null || "backlog".equals(oldState), WORKSPACE_ASSIGN_FIRST);
            }
            t.setAssigneeUserId(next);
        }
        for (String flag : List.of("isMilestone", "requiresApprovalFlag")) if (r.has(flag)) check(r.get(flag).isBoolean(), WORKSPACE_INVALID_STATE);
        if (r.has("isMilestone")) t.setIsMilestone(r.get("isMilestone").asBoolean());
        if (r.has("requiresApprovalFlag")) t.setRequiresApproval(r.get("requiresApprovalFlag").asBoolean());
        check(!(oldMilestone && !Boolean.TRUE.equals(t.getIsMilestone()) || oldFlag && !Boolean.TRUE.equals(t.getRequiresApproval())) || c.manager(), WORKSPACE_APPROVAL_FLAG_MANAGER_ONLY);
        if (t.getParentId() != null && !approval(t)) check(Objects.equals(creator(t), task(t.getParentId()).getAssigneeUserId()), WORKSPACE_ROUTING_LOCKED);
        if (approval(t) != oldApproval) {
            check(Set.of("backlog", "todo").contains(oldState) && tasks.selectCount(new LambdaQueryWrapperX<PmsWorkItemDO>().eq(PmsWorkItemDO::getParentId, id).eq(PmsWorkItemDO::getLifecycleStatus, 1)) == 0, WORKSPACE_ROUTING_LOCKED); entry(t, c);
        }
        if (approval(t) && !Objects.equals(oldAssignee, t.getAssigneeUserId()) && Set.of("backlog", "todo").contains(oldState)) entry(t, c);
        for (PmsWorkItemDO child : children(projectTasks(t.getProjectId()), id)) {
            if (oldAssignee != null && !Objects.equals(oldAssignee, t.getAssigneeUserId()) && Objects.equals(creator(child), oldAssignee) && !approval(child)) {
                child.setArchivedOwnerId(oldAssignee); save(child);
            } else if (oldAssignee == null && t.getAssigneeUserId() != null && child.getAssigneeUserId() == null && !"done".equals(state(child))) {
                child.setAssigneeUserId(t.getAssigneeUserId()); entry(child, c); save(child);
            }
        }
        if (r.has("collaboratorIds")) {
            List<Long> cs = ids(r, "collaboratorIds", WORKSPACE_INVALID_ASSIGNEE);
            check(cs.stream().allMatch(user -> c.level(user) <= 4), WORKSPACE_INVALID_ASSIGNEE);
            collaborators.deletePhysically(id, null);
            for (Long user : cs) if (!Objects.equals(user, t.getAssigneeUserId())) {
                PmsWorkItemMemberDO m = new PmsWorkItemMemberDO(); m.setProjectId(t.getProjectId()); m.setWorkItemId(id); m.setUserId(user); collaborators.insert(m);
            }
        } else if (r.has("assigneeId") && t.getAssigneeUserId() != null) collaborators.deletePhysically(id, t.getAssigneeUserId());
        save(t); recalculate(id); activity(c, t, "task_updated", Map.of()); linkFiles(c, t, oldFiles); return result(task(id), c);
    }
    @Override public void recycleTask(Long id) {
        PmsWorkItemDO t = task(id); Context c = context(t.getProjectId(), true); t = task(id); check(c.manager(), WORKSPACE_FORBIDDEN);
        List<PmsWorkItemDO> all = tasks.selectList(new LambdaQueryWrapperX<PmsWorkItemDO>().eq(PmsWorkItemDO::getProjectId, t.getProjectId())
                .eq(PmsWorkItemDO::getLifecycleStatus, 1));
        Map<Long, List<Long>> descendants = new HashMap<>();
        for (PmsWorkItemDO item : all) descendants.computeIfAbsent(item.getParentId(), key -> new ArrayList<>()).add(item.getId());
        Set<Long> seen = new HashSet<>(); Deque<Long> pending = new ArrayDeque<>(); pending.add(id);
        while (!pending.isEmpty()) {
            Long current = pending.removeFirst(); if (!seen.add(current)) continue;
            pending.addAll(descendants.getOrDefault(current, List.of()));
        }
        LocalDateTime now = LocalDateTime.now();
        for (Long target : seen) tasks.updateLifecycleStatusById(target, PmsWorkItemLifecycleStatusEnum.RECYCLED.getStatus(), null, now);
        // A corrupt cycle can put the parent in the recycled subtree too.
        if (t.getParentId() != null && !seen.contains(t.getParentId())) recalculate(t.getParentId());
        // Every member sees the project feed, but visible() may hide nested task titles from them.
        activity(c, null, "task_deleted", Map.of("code", c.project.getCode() + "-" + t.getSerialNumber(),
                "title", t.getParentId() == null ? t.getName() : "", "descendantCount", seen.size() - 1));
    }
    @Override public Task createSubtask(SubtaskCreate r) {
        PmsWorkItemDO parent = task(r.parentId()); Context c = context(parent.getProjectId(), true); parent = task(r.parentId()); view(parent, c);
        check(depth(parent) < MAX_DEPTH, WORKSPACE_MAX_DEPTH_REACHED);
        check(active(parent) && approval(parent) && open(parent) && (Objects.equals(c.actor, parent.getAssigneeUserId()) ? c.writer() : c.manager()), WORKSPACE_SUBTASKS_LOCKED);
        check(children(projectTasks(parent.getProjectId()), parent.getId()).size() < MAX_CHILDREN, WORKSPACE_SUBTASK_LIMIT_REACHED);
        check(r.title() != null && !r.title().isBlank() && r.title().trim().length() <= 100, WORKSPACE_TITLE_REQUIRED); check(r.assigneeId() != null && c.assignable(r.assigneeId()), WORKSPACE_INVALID_ASSIGNEE);
        PmsWorkItemDO t = insertChild(c, parent, r.title(), r.assigneeId(), Boolean.TRUE.equals(r.isMilestone()), Boolean.TRUE.equals(r.requiresApprovalFlag()));
        recalculate(parent.getId()); activity(c, parent, "subtask_created", Map.of("title", t.getName())); return result(t, c);
    }
    @Override public void deleteSubtask(Long id) {
        PmsWorkItemDO child = task(id); Context c = context(child.getProjectId(), true); child = task(id);
        check(child.getParentId() != null, WORKSPACE_SUBTASK_REQUIRED); check(personalEditable(child, c), WORKSPACE_SUBTASKS_LOCKED);
        check(tasks.selectCount(PmsWorkItemDO::getParentId, id) == 0, WORKSPACE_ROUTING_LOCKED); tasks.deleteById(id);
        recalculate(child.getParentId()); activity(c, task(child.getParentId()), "subtask_deleted", Map.of("title", child.getName()));
    }
    @Override public Task toggleSubtask(Toggle r) {
        PmsWorkItemDO child = task(r.id()); Context c = context(child.getProjectId(), true); child = task(r.id());
        check(child.getParentId() != null, WORKSPACE_SUBTASK_REQUIRED); check(personalEditable(child, c), WORKSPACE_SUBTASKS_LOCKED); check(r.done() != null, WORKSPACE_INVALID_STATE);
        setState(child, r.done() ? "done" : "todo"); child.setProgress(r.done() ? 100 : 0); child.setCompletedAt(r.done() ? LocalDateTime.now() : null); save(child);
        recalculate(child.getParentId()); activity(c, task(child.getParentId()), "subtask_toggled", Map.of("title", child.getName(), "done", r.done() ? 1 : 0)); return result(child, c);
    }
    @Override public Task transitionTask(Transition r) {
        PmsWorkItemDO t = task(r.id()); Context c = context(t.getProjectId(), true); t = task(r.id());
        check(active(t), WORKSPACE_ARCHIVED_SUBTASK); check(approval(t), WORKSPACE_PERSONAL_STEP_NO_WORKFLOW);
        Rule rule = r.action() == null ? null : TRANSITIONS.get(r.action()); check(rule != null && rule.from.equals(state(t)), WORKSPACE_INVALID_STATE);
        if (!rule.reviewer) {
            check(t.getAssigneeUserId() != null, WORKSPACE_ASSIGN_FIRST); check(Objects.equals(c.actor, t.getAssigneeUserId()) && c.writer(), WORKSPACE_ASSIGNEE_ONLY);
        } else {
            boolean selfActor = Objects.equals(c.actor, t.getAssigneeUserId()), selfAssigned = Objects.equals(creator(t), t.getAssigneeUserId());
            check(t.getAssigneeUserId() != null && (selfActor
                    ? selfAssigned && (c.manager() || (t.getParentId() != null && c.writer()))
                    : c.manager() || (Objects.equals(c.actor, creator(t)) && c.writer())), WORKSPACE_REVIEWER_ONLY);
        }
        List<PmsWorkItemDO> cs = children(projectTasks(t.getProjectId()), t.getId());
        if ("submitReview".equals(r.action())) check(cs.stream().allMatch(ch -> "done".equals(state(ch))), WORKSPACE_UNFINISHED_SUBTASKS_BLOCKED);
        Map<String, Object> params = Map.of();
        if ("updateProgress".equals(r.action())) {
            check(cs.isEmpty(), WORKSPACE_PROGRESS_AUTO_DERIVED);
            check(r.payload() != null && r.payload().path("progress").isIntegralNumber() && r.payload().path("progress").canConvertToInt(), WORKSPACE_INVALID_PROGRESS);
            int progress = r.payload().get("progress").intValue(); check(progress >= 1 && progress <= 99, WORKSPACE_INVALID_PROGRESS); t.setProgress(progress); params = Map.of("progress", progress);
        }
        if ("reject".equals(r.action())) {
            String reason = r.payload() == null || !r.payload().path("reason").isString() ? "" : r.payload().get("reason").asString().trim();
            check(!reason.isEmpty() && reason.length() <= 500, WORKSPACE_REASON_REQUIRED); t.setReturnReason(reason); params = Map.of("reason", reason);
        }
        rule.effect.accept(t); setState(t, rule.to); save(t); recalculate(t.getParentId()); activity(c, t, rule.activity, params); return result(t, c);
    }
    private Comment commentVO(PmsWorkItemCommentDO c) {
        return new Comment(c.getId(), c.getWorkItemId(), c.getMainId() == null || c.getMainId() == 0 ? null : c.getMainId(), c.getUserId(), c.getContent(), iso(c.getCreateTime()));
    }
    @Override public List<Comment> listComments(Long taskId) {
        PmsWorkItemDO t = task(taskId); Context c = context(t.getProjectId(), false); view(t, c);
        return comments.selectList(new LambdaQueryWrapperX<PmsWorkItemCommentDO>().eq(PmsWorkItemCommentDO::getWorkItemId, taskId).orderByAsc(PmsWorkItemCommentDO::getId)).stream().map(this::commentVO).toList();
    }
    @Override public Comment createComment(CommentCreate r) {
        PmsWorkItemDO t = task(r.taskId()); Context c = context(t.getProjectId(), true); t = task(r.taskId()); view(t, c);
        check(active(t), WORKSPACE_ARCHIVED_SUBTASK); check(c.member(), WORKSPACE_FORBIDDEN); check(r.content() != null && !r.content().isBlank(), WORKSPACE_COMMENT_REQUIRED);
        PmsWorkItemCommentDO parent = r.parentId() == null ? null : comments.selectById(r.parentId());
        check(r.parentId() == null || (parent != null && Objects.equals(parent.getWorkItemId(), t.getId())), WORKSPACE_COMMENT_NOT_FOUND);
        PmsWorkItemCommentDO comment = new PmsWorkItemCommentDO(); comment.setWorkItemId(t.getId()); comment.setUserId(c.actor); comment.setMainId(r.parentId() == null ? 0L : r.parentId());
        comment.setContent(r.content().trim()); if (parent != null) comment.setReplyUserId(parent.getUserId()); comments.insert(comment); activity(c, t, "comment_added", Map.of()); return commentVO(comment);
    }
    private Map<String, FileDO> fileMetadata(Collection<String> urls) {
        if (urls.isEmpty()) return Map.of();
        // shortcut: FileApi exposes no metadata query; use infra's mapper until that API is added.
        return files.selectList(new LambdaQueryWrapperX<FileDO>().in(FileDO::getUrl, urls)).stream().collect(Collectors.toMap(FileDO::getUrl, f -> f, (a, b) -> a));
    }
    private static String fileName(String url) { String path = url.split("[?#]", 2)[0]; return path.substring(path.lastIndexOf('/') + 1); }
    private void linkFiles(Context c, PmsWorkItemDO t, List<String> previous) {
        Set<String> urls = new HashSet<>(previous); urls.addAll(list(t.getFileUrls()));
        Map<String, FileDO> metadata = fileMetadata(urls);
        for (String url : list(t.getFileUrls())) if (!previous.contains(url)) activity(c, t, "file_added", Map.of("name", metadata.containsKey(url) ? str(metadata.get(url).getName()) : fileName(url)));
        for (String url : previous) if (!list(t.getFileUrls()).contains(url)) activity(c, t, "file_removed", Map.of("name", metadata.containsKey(url) ? str(metadata.get(url).getName()) : url));
    }
    @Override public List<ProjectFile> listProjectFiles(Long projectId) {
        Context c = context(projectId, false); List<PmsWorkItemDO> all = projectTasks(projectId); Set<Long> subs = subordinates(c.actor);
        List<PmsWorkItemDO> visible = all.stream().filter(t -> visible(t, c, all, subs)).toList();
        Map<String, FileDO> metadata = fileMetadata(visible.stream().flatMap(t -> list(t.getFileUrls()).stream()).distinct().toList());
        List<ProjectFile> result = new ArrayList<>();
        for (PmsWorkItemDO t : visible) for (String url : list(t.getFileUrls())) {
            FileDO f = metadata.get(url); result.add(new ProjectFile(f == null ? -1L - result.size() : f.getId(), url, f == null ? fileName(url) : f.getName(), f == null ? "application/octet-stream" : f.getType(),
                    f == null ? 0L : f.getSize(), f == null ? creator(t) : numericId(f.getCreator()), f == null ? iso(t.getCreateTime()) : iso(f.getCreateTime()), t.getId(), c.project.getCode() + "-" + t.getSerialNumber(), t.getName()));
        }
        return result;
    }
    @Override public Task removeTaskFile(RemoveFile r) {
        PmsWorkItemDO t = task(r.taskId()); Context c = context(t.getProjectId(), true); t = task(r.taskId()); view(t, c);
        check(uploadable(t, c), WORKSPACE_FORBIDDEN); List<String> old = list(t.getFileUrls()); check(old.contains(r.url()), WORKSPACE_FILE_NOT_FOUND);
        t.setFileUrls(old.stream().filter(url -> !url.equals(r.url())).toList()); save(t); linkFiles(c, t, old); return result(t, c);
    }
    @Override public List<Activity> listActivities(Long projectId, Long taskId) {
        if (taskId != null) { PmsWorkItemDO t = task(taskId); check(projectId == null || projectId.equals(t.getProjectId()), WORKSPACE_PROJECT_MISMATCH); projectId = t.getProjectId(); view(t, context(projectId, false)); }
        List<Project> ps = projectId == null ? listProjects(null, null) : List.of(projectVO(context(projectId, false)));
        List<Activity> result = new ArrayList<>();
        for (Project p : ps) {
            Context c = context(p.id(), false); List<PmsWorkItemDO> all = projectTasks(p.id()); Map<Long, PmsWorkItemDO> byId = all.stream().collect(Collectors.toMap(PmsWorkItemDO::getId, t -> t)); Set<Long> subs = subordinates(c.actor);
            for (PmsWorkItemActivityDO a : activities.selectList(new LambdaQueryWrapperX<PmsWorkItemActivityDO>().eq(PmsWorkItemActivityDO::getProjectId, p.id()).eqIfPresent(PmsWorkItemActivityDO::getWorkItemId, taskId).isNotNull(PmsWorkItemActivityDO::getActionCode))) {
                PmsWorkItemDO t = a.getWorkItemId() == null ? null : byId.get(a.getWorkItemId());
                if (a.getWorkItemId() != null && (t == null || !visible(t, c, all, subs))) continue;
                result.add(new Activity(a.getId(), p.id(), t == null ? null : t.getId(), t == null ? "" : p.code() + "-" + t.getSerialNumber(), t == null ? "" : t.getName(), a.getOperatorUserId(), a.getActionCode(),
                        a.getActionParams() == null ? Map.of() : JsonUtils.parseObject(a.getActionParams(), Map.class), iso(a.getCreateTime())));
            }
        }
        result.sort(Comparator.comparing(Activity::createdAt).reversed()); return result;
    }
    @SuppressWarnings("unchecked") private Map<String, Object> draftVO(PmsTaskDraftDO d) {
        Map<String, Object> out = new LinkedHashMap<>(JsonUtils.parseObject(d.getPayload(), Map.class)); out.put("id", d.getId()); out.put("projectId", d.getProjectId()); out.put("creatorId", d.getUserId()); out.put("updatedAt", iso(d.getUpdateTime())); return out;
    }
    @Override public List<Map<String, Object>> listTaskDrafts(Long projectId) {
        check(getLoginUserId() != null, WORKSPACE_FORBIDDEN);
        return drafts.selectList(new LambdaQueryWrapperX<PmsTaskDraftDO>().eq(PmsTaskDraftDO::getUserId, getLoginUserId()).eqIfPresent(PmsTaskDraftDO::getProjectId, projectId).orderByDesc(PmsTaskDraftDO::getUpdateTime)).stream().map(this::draftVO).toList();
    }
    @Override public Map<String, Object> saveTaskDraft(JsonNode r) {
        Long projectId = longField(r, "projectId", WORKSPACE_PROJECT_NOT_FOUND); Context c = context(projectId, true); check(c.writer(), WORKSPACE_FORBIDDEN);
        PmsTaskDraftDO d = r.hasNonNull("id") ? drafts.selectById(longField(r, "id", WORKSPACE_TASK_NOT_FOUND)) : null;
        if (d != null && !Objects.equals(d.getUserId(), c.actor)) d = null;
        boolean insert = d == null; if (insert) d = new PmsTaskDraftDO();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("title", r.path("title").asString("").trim()); payload.put("description", r.path("description").asString(""));
        payload.put("priority", r.path("priority").asString("medium")); payload.put("status", r.path("status").asString("backlog"));
        for (String key : List.of("assigneeId", "startDate", "dueDate")) payload.put(key, r.hasNonNull(key) ? JsonUtils.parseObject(r.get(key).toString(), Object.class) : null);
        for (String key : List.of("labelIds", "subtasks", "fileUrls", "uploaded")) { check(!r.has(key) || r.get(key).isArray(), WORKSPACE_INVALID_STATE); payload.put(key, r.has(key) ? JsonUtils.parseObject(r.get(key).toString(), List.class) : List.of()); }
        d.setProjectId(projectId); d.setUserId(c.actor); d.setPayload(JsonUtils.toJsonString(payload)); d.setUpdateTime(LocalDateTime.now()); if (insert) drafts.insert(d); else drafts.updateById(d); return draftVO(d);
    }
    @Override public void deleteTaskDraft(Long id) {
        check(getLoginUserId() != null, WORKSPACE_FORBIDDEN); drafts.delete(new LambdaQueryWrapperX<PmsTaskDraftDO>().eq(PmsTaskDraftDO::getId, id).eq(PmsTaskDraftDO::getUserId, getLoginUserId()));
    }
    @Override public List<Label> listLabels() {
        return labels.selectList(PmsWorkItemLabelDO::getProjectId, 0L).stream().map(l -> new Label(l.getId(), l.getName(), l.getColor())).toList();
    }
}

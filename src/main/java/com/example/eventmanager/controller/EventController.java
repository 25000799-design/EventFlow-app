package com.example.eventmanager.controller;

import com.example.eventmanager.model.Event;
import com.example.eventmanager.model.GroupDivision;
import com.example.eventmanager.model.GroupFile;
import com.example.eventmanager.model.JobScope;
import com.example.eventmanager.model.Task;
import com.example.eventmanager.model.TeamMember;
import com.example.eventmanager.repository.EventRepository;
import com.example.eventmanager.repository.GroupDivisionRepository;
import com.example.eventmanager.repository.GroupFileRepository;
import com.example.eventmanager.repository.JobScopeRepository;
import com.example.eventmanager.repository.TaskRepository;
import com.example.eventmanager.repository.TeamMemberRepository;
import com.example.eventmanager.service.FileStorageService;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Controller
public class EventController {

    private final EventRepository eventRepo;
    private final GroupDivisionRepository groupRepo;
    private final TaskRepository taskRepo;
    private final TeamMemberRepository memberRepo;
    private final JobScopeRepository jobScopeRepo;
    private final GroupFileRepository fileRepo;
    private final FileStorageService storage;

    public EventController(EventRepository eventRepo, GroupDivisionRepository groupRepo,
                           TaskRepository taskRepo, TeamMemberRepository memberRepo,
                           JobScopeRepository jobScopeRepo, GroupFileRepository fileRepo,
                           FileStorageService storage) {
        this.eventRepo = eventRepo;
        this.groupRepo = groupRepo;
        this.taskRepo = taskRepo;
        this.memberRepo = memberRepo;
        this.jobScopeRepo = jobScopeRepo;
        this.fileRepo = fileRepo;
        this.storage = storage;
    }

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    // ---------- Helpers ----------

    private String countdown(Event event) {
        if (event.getEventDate() == null) return null;
        long totalMinutes = Duration.between(LocalDateTime.now(), event.getEventDate().atStartOfDay()).toMinutes();
        if (totalMinutes < 0) return "Event has passed";
        long days = totalMinutes / (60 * 24);
        long hours = (totalMinutes % (60 * 24)) / 60;
        long minutes = totalMinutes % 60;
        return days + " days " + hours + " h " + minutes + " min";
    }

    private void flash(RedirectAttributes ra, String message) {
        ra.addFlashAttribute("toast", message);
    }

    // ---------- Landing page: all events ----------

    @GetMapping("/")
    public String eventsHome(Model model) {
        List<Event> events = eventRepo.findAll();
        record EventCard(Event event, String countdown, long tasks, long done, long members, int pct, long overdue) {}
        List<EventCard> cards = new ArrayList<>();
        for (Event ev : events) {
            List<Task> tasks = taskRepo.findByGroupEventIdOrderByDueDateTimeAsc(ev.getId());
            long done = tasks.stream().filter(t -> t.getStatus() == Task.Status.DONE).count();
            long overdue = tasks.stream().filter(Task::isOverdue).count();
            long members = groupRepo.findByEventIdOrderByNameAsc(ev.getId()).stream()
                    .mapToLong(g -> g.getMembers().size()).sum();
            int pct = tasks.isEmpty() ? 0 : (int) (done * 100 / tasks.size());
            cards.add(new EventCard(ev, countdown(ev), tasks.size(), done, members, pct, overdue));
        }
        model.addAttribute("events", events);
        model.addAttribute("cards", cards);
        model.addAttribute("page", "events");
        model.addAttribute("groupsByEvent", java.util.Map.<Long, List<GroupDivision>>of());
        model.addAttribute("activeEventId", (Long) null);
        model.addAttribute("activeGroupId", (Long) null);
        return "events";
    }

    // ---------- Dashboard ----------

    @GetMapping("/events/{id}")
    public String dashboard(@PathVariable Long id, Model model) {
        List<Event> events = eventRepo.findAll();
        Event current = eventRepo.findById(id).orElse(null);
        if (current == null) return "redirect:/";
        model.addAttribute("events", events);
        model.addAttribute("activeEventId", current.getId());
        model.addAttribute("activeGroupId", (Long) null);
        model.addAttribute("page", "dashboard");
        List<GroupDivision> groups = groupRepo.findByEventIdOrderByNameAsc(current.getId());

        java.util.Map<Long, List<GroupDivision>> groupsByEvent = new java.util.LinkedHashMap<>();
        for (Event ev : events) {
            groupsByEvent.put(ev.getId(), groupRepo.findByEventIdOrderByNameAsc(ev.getId()));
        }
        model.addAttribute("groupsByEvent", groupsByEvent);
        List<Task> tasks = taskRepo.findByGroupEventIdOrderByDueDateTimeAsc(current.getId());

        long done = tasks.stream().filter(t -> t.getStatus() == Task.Status.DONE).count();
        long inProgress = tasks.stream().filter(t -> t.getStatus() == Task.Status.IN_PROGRESS).count();
        long todo = tasks.stream().filter(t -> t.getStatus() == Task.Status.TODO).count();
        long overdue = tasks.stream().filter(Task::isOverdue).count();

        // Important tasks: ranked overdue-high > high > medium > low
        List<Task> important = tasks.stream()
                .filter(t -> t.getStatus() != Task.Status.DONE)
                .sorted(Comparator.comparingInt(Task::importanceRank)
                        .thenComparing(t -> t.getDueDateTime() == null
                                ? LocalDateTime.MAX : t.getDueDateTime()))
                .limit(8)
                .toList();

        // Reminders
        record Reminder(Task task, boolean overdue, LocalDateTime due) {}
        List<Reminder> reminders = new ArrayList<>();
        for (Task t : tasks) {
            if (t.isOverdue() || t.isDueSoon()) {
                reminders.add(new Reminder(t, t.isOverdue(), t.getDueDateTime()));
            }
        }
        reminders.sort(Comparator.comparing(Reminder::due));

        // Group stats
        record GroupStat(GroupDivision group, long tasks, long done, long members, int pct) {}
        List<GroupStat> groupStats = groups.stream().map(g -> {
            List<Task> gt = g.getTasks();
            long d = gt.stream().filter(t -> t.getStatus() == Task.Status.DONE).count();
            int pct = gt.isEmpty() ? 0 : (int) (d * 100 / gt.size());
            return new GroupStat(g, gt.size(), d, g.getMembers().size(), pct);
        }).toList();

        model.addAttribute("currentEvent", current);
        model.addAttribute("groups", groups);
        model.addAttribute("groupsByEvent", groupsByEvent);
        model.addAttribute("tasks", tasks);
        model.addAttribute("importantTasks", important);
        model.addAttribute("reminders", reminders);
        model.addAttribute("groupStats", groupStats);
        model.addAttribute("countdown", countdown(current));
        model.addAttribute("doneCount", done);
        model.addAttribute("inProgressCount", inProgress);
        model.addAttribute("todoCount", todo);
        model.addAttribute("overdueCount", overdue);
        model.addAttribute("totalCount", tasks.size());
        model.addAttribute("priorities", Task.Priority.values());
        model.addAttribute("statuses", Task.Status.values());
        model.addAttribute("categories", fileCategories());
        model.addAttribute("dtFmt", DT_FMT);
        return "dashboard";
    }

    // ---------- Gantt chart ----------

    @GetMapping("/events/{id}/gantt")
    public String gantt(@PathVariable Long id, Model model) {
        Event event = eventRepo.findById(id).orElse(null);
        if (event == null) return "redirect:/";

        List<GroupDivision> groups = groupRepo.findByEventIdOrderByNameAsc(id);
        List<Task> tasks = taskRepo.findByGroupEventIdOrderByDueDateTimeAsc(id);

        // Timeline bounds: earliest task start (or event-typical window) to latest due (or event date)
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime min = tasks.stream()
                .map(Task::chartStart)
                .filter(java.util.Objects::nonNull)
                .min(Comparator.naturalOrder())
                .orElse(now.minusDays(14));
        LocalDateTime max = tasks.stream()
                .map(Task::getDueDateTime)
                .filter(java.util.Objects::nonNull)
                .max(Comparator.naturalOrder())
                .orElse(event.getEventDate() != null ? event.getEventDate().atStartOfDay() : now.plusDays(14));
        max = max.plusDays(1).withHour(0).withMinute(0);
        if (!min.isBefore(max)) max = min.plusDays(7);
        long totalMinutes = Duration.between(min, max).toMinutes();

        record GanttTask(Task task, LocalDateTime start, LocalDateTime end, int leftPct, int widthPct) {}
        List<GanttTask> bars = new ArrayList<>();
        for (Task t : tasks) {
            LocalDateTime start = t.chartStart();
            LocalDateTime end = t.getDueDateTime();
            if (start == null && end == null) continue;
            if (start == null) start = min;
            if (end == null) end = max;
            if (end.isBefore(start)) {
                LocalDateTime tmp = start;
                start = end;
                end = tmp;
            }
            long fromStart = Duration.between(min, start).toMinutes();
            long len = Duration.between(start, end).toMinutes();
            int left = totalMinutes <= 0 ? 0 : (int) Math.round(fromStart * 100.0 / totalMinutes);
            int width = totalMinutes <= 0 ? 0 : Math.max(1, (int) Math.round(len * 100.0 / totalMinutes));
            bars.add(new GanttTask(t, start, end, Math.max(0, Math.min(100, left)), Math.min(100, width)));
        }

        long dayCount = Math.max(1, Duration.between(min, max).toDays());
        List<java.time.LocalDate> dayTicks = new ArrayList<>();
        // ~12 evenly spaced date labels
        int stepDays = (int) Math.max(1, Math.round(dayCount / 12.0));
        for (java.time.LocalDate d = min.toLocalDate(); !d.isAfter(max.toLocalDate()); d = d.plusDays(stepDays)) {
            dayTicks.add(d);
        }
        int todayPct = -1;
        if (!now.isBefore(min) && !now.isAfter(max)) {
            todayPct = (int) Math.round(Duration.between(min, now).toMinutes() * 100.0 / totalMinutes);
        }

        model.addAttribute("event", event);
        model.addAttribute("events", eventRepo.findAll());
        model.addAttribute("groupsByEvent", groupsByEventMap(eventRepo.findAll()));
        model.addAttribute("activeEventId", event.getId());
        model.addAttribute("activeGroupId", (Long) null);
        model.addAttribute("page", "gantt");
        model.addAttribute("groups", groups);
        model.addAttribute("bars", bars);
        model.addAttribute("minDate", min);
        model.addAttribute("maxDate", max);
        model.addAttribute("dayTicks", dayTicks);
        model.addAttribute("todayPct", todayPct);
        model.addAttribute("dtFmt", DT_FMT);
        return "gantt";
    }

    // ---------- Group dashboard ----------

    @GetMapping("/groups/{id}")
    public String groupDashboard(@PathVariable Long id,
                                 @RequestParam(defaultValue = "all") String filter,
                                 @RequestParam(defaultValue = "due") String sort,
                                 @RequestParam(required = false) String month,
                                 Model model) {
        GroupDivision group = groupRepo.findById(id).orElse(null);
        if (group == null) return "redirect:/";
        Event event = group.getEvent();

        List<Task> allTasks = new ArrayList<>(taskRepo.findByGroupId(group.getId()));
        Comparator<Task> sorter = switch (sort) {
            case "priority" -> Comparator.comparingInt(Task::importanceRank);
            case "title" -> Comparator.comparing(Task::getTitle, String.CASE_INSENSITIVE_ORDER);
            default -> Comparator.comparing(
                    (Task t) -> t.getDueDateTime() == null ? LocalDateTime.MAX : t.getDueDateTime());
        };

        List<Task> filtered = allTasks.stream()
                .filter(t -> switch (filter) {
                    case "todo" -> t.getStatus() == Task.Status.TODO;
                    case "inprogress" -> t.getStatus() == Task.Status.IN_PROGRESS;
                    case "done" -> t.getStatus() == Task.Status.DONE;
                    case "high" -> t.getPriority() == Task.Priority.HIGH;
                    case "overdue" -> t.isOverdue();
                    default -> true;
                })
                .sorted(sorter)
                .toList();

        long done = allTasks.stream().filter(t -> t.getStatus() == Task.Status.DONE).count();
        long inProgress = allTasks.stream().filter(t -> t.getStatus() == Task.Status.IN_PROGRESS).count();
        long todo = allTasks.stream().filter(t -> t.getStatus() == Task.Status.TODO).count();
        long overdue = allTasks.stream().filter(Task::isOverdue).count();
        int pct = allTasks.isEmpty() ? 0 : (int) (done * 100 / allTasks.size());

        List<JobScope> scopes = jobScopeRepo.findByGroupIdOrderByCompletedAscIdAsc(group.getId());
        List<GroupFile> files = fileRepo.findByGroupIdOrderByUploadedAtDesc(group.getId());
        List<GroupFile> previews = files.stream().filter(GroupFile::isPreviewable).limit(3).toList();

        // ---- Division calendar (month grid) ----
        java.time.YearMonth calMonth;
        try {
            calMonth = (month == null || month.isBlank()) ? java.time.YearMonth.now()
                    : java.time.YearMonth.parse(month);
        } catch (Exception e) {
            calMonth = java.time.YearMonth.now();
        }
        java.time.LocalDate firstOfMonth = calMonth.atDay(1);
        int leadingBlanks = firstOfMonth.getDayOfWeek().getValue() % 7; // Sunday-first grid
        record CalDay(java.time.LocalDate date, List<Task> dueTasks) {}
        List<CalDay> calendarDays = new ArrayList<>();
        for (int i = 0; i < leadingBlanks; i++) calendarDays.add(new CalDay(null, List.of()));
        java.util.Map<java.time.LocalDate, List<Task>> byDate = new java.util.HashMap<>();
        for (Task t : allTasks) {
            if (t.getDueDateTime() == null) continue;
            byDate.computeIfAbsent(t.getDueDateTime().toLocalDate(), k -> new ArrayList<>()).add(t);
        }
        for (java.time.LocalDate d = firstOfMonth; !d.isAfter(calMonth.atEndOfMonth()); d = d.plusDays(1)) {
            calendarDays.add(new CalDay(d, byDate.getOrDefault(d, List.of())));
        }

        model.addAttribute("group", group);
        model.addAttribute("event", event);
        model.addAttribute("events", eventRepo.findAll());
        model.addAttribute("groupsByEvent", groupsByEventMap(eventRepo.findAll()));
        model.addAttribute("activeEventId", event.getId());
        model.addAttribute("activeGroupId", group.getId());
        model.addAttribute("page", "group");
        model.addAttribute("tasks", filtered);
        model.addAttribute("allTasks", allTasks);
        model.addAttribute("filter", filter);
        model.addAttribute("sort", sort);
        model.addAttribute("members", group.getMembers());
        model.addAttribute("jobScopes", scopes);
        model.addAttribute("files", files);
        model.addAttribute("previews", previews);
        model.addAttribute("doneCount", done);
        model.addAttribute("inProgressCount", inProgress);
        model.addAttribute("todoCount", todo);
        model.addAttribute("overdueCount", overdue);
        model.addAttribute("totalCount", allTasks.size());
        model.addAttribute("completionPct", pct);
        model.addAttribute("priorities", Task.Priority.values());
        model.addAttribute("statuses", Task.Status.values());
        model.addAttribute("categories", fileCategories());
        model.addAttribute("dtFmt", DT_FMT);
        model.addAttribute("calendarDays", calendarDays);
        model.addAttribute("calMonth", calMonth);
        model.addAttribute("today", java.time.LocalDate.now());
        return "group";
    }

    // ---------- Event CRUD ----------

    @PostMapping("/events")
    public String createEvent(@RequestParam String name,
                              @RequestParam(required = false)
                              @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) LocalDate eventDate,
                              @RequestParam(required = false) String venue,
                              @RequestParam(required = false) String description,
                              RedirectAttributes ra) {
        if (name == null || name.isBlank()) {
            flash(ra, "Event name is required.");
            return "redirect:/";
        }
        Event e = new Event(name.trim(), eventDate, description);
        e.setVenue(venue);
        eventRepo.save(e);
        for (String def : new String[]{"Logistics", "Publicity", "Catering"}) {
            GroupDivision g = new GroupDivision();
            g.setName(def);
            g.setEvent(e);
            groupRepo.save(g);
        }
        flash(ra, "Event '" + name + "' created with default groups.");
        return "redirect:/events/" + e.getId();
    }

    @PostMapping("/events/{id}/edit")
    public String editEvent(@PathVariable Long id,
                            @RequestParam String name,
                            @RequestParam(required = false)
                            @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) LocalDate eventDate,
                            @RequestParam(required = false) String venue,
                            @RequestParam(required = false) String description,
                            RedirectAttributes ra) {
        eventRepo.findById(id).ifPresent(e -> {
            e.setName(name.trim());
            e.setEventDate(eventDate);
            e.setVenue(venue);
            e.setDescription(description);
            eventRepo.save(e);
        });
        flash(ra, "Event updated.");
        return "redirect:/events/" + id;
    }

    @PostMapping("/events/{id}/delete")
    public String deleteEvent(@PathVariable Long id, RedirectAttributes ra) {
        Event e = eventRepo.findById(id).orElse(null);
        if (e != null) {
            for (GroupDivision g : groupRepo.findByEventIdOrderByNameAsc(id)) {
                for (GroupFile f : g.getFiles()) {
                    storage.delete(f.getStoredFileName());
                }
            }
            eventRepo.delete(e);
        }
        flash(ra, "Event deleted.");
        return "redirect:/";
    }

    // ---------- Group CRUD ----------

    @PostMapping("/events/{eventId}/groups")
    public String addGroup(@PathVariable Long eventId, @RequestParam String name,
                           @RequestParam(required = false) String description,
                           RedirectAttributes ra) {
        eventRepo.findById(eventId).ifPresent(e -> {
            GroupDivision g = new GroupDivision();
            g.setName(name.trim());
            g.setDescription(description);
            g.setEvent(e);
            groupRepo.save(g);
        });
        flash(ra, "Group '" + name + "' added.");
        return "redirect:/events/" + eventId;
    }

    @PostMapping("/groups/{id}/edit")
    public String editGroup(@PathVariable Long id, @RequestParam String name,
                            @RequestParam(required = false) String description,
                            @RequestParam(required = false) Long leaderId,
                            RedirectAttributes ra) {
        GroupDivision g = groupRepo.findById(id).orElse(null);
        if (g != null) {
            g.setName(name.trim());
            g.setDescription(description);
            g.setLeader(leaderId != null ? memberRepo.findById(leaderId).orElse(null) : null);
            groupRepo.save(g);
            flash(ra, "Group updated.");
            return "redirect:/groups/" + id;
        }
        return "redirect:/";
    }

    @PostMapping("/groups/{id}/delete")
    public String deleteGroup(@PathVariable Long id, RedirectAttributes ra) {
        GroupDivision g = groupRepo.findById(id).orElse(null);
        if (g != null) {
            Long eventId = g.getEvent().getId();
            for (GroupFile f : g.getFiles()) {
                storage.delete(f.getStoredFileName());
            }
            groupRepo.delete(g);
            flash(ra, "Group '" + g.getName() + "' and its contents were deleted.");
            return "redirect:/events/" + eventId;
        }
        return "redirect:/";
    }

    // ---------- Team members ----------

    @PostMapping("/groups/{id}/members")
    public String addMember(@PathVariable Long id, @RequestParam String name,
                            @RequestParam(required = false) String role,
                            @RequestParam(required = false) String contact,
                            RedirectAttributes ra) {
        groupRepo.findById(id).ifPresent(g -> {
            TeamMember m = new TeamMember(name.trim(), role);
            m.setContact(contact);
            m.setGroup(g);
            memberRepo.save(m);
        });
        flash(ra, "Member added.");
        return "redirect:/groups/" + id;
    }

    @PostMapping("/members/{id}/delete")
    public String deleteMember(@PathVariable Long id, RedirectAttributes ra) {
        memberRepo.findById(id).ifPresent(m -> {
            Long gid = m.getGroup().getId();
            if (m.getGroup().getLeader() != null && m.getGroup().getLeader().getId().equals(id)) {
                m.getGroup().setLeader(null);
                groupRepo.save(m.getGroup());
            }
            memberRepo.delete(m);
            flash(ra, "Member removed.");
            return;
        });
        return "redirect:/groups/" + id;
    }

    // ---------- Task CRUD ----------

    @PostMapping("/groups/{groupId}/tasks")
    public String addTask(@PathVariable Long groupId,
                          @RequestParam String title,
                          @RequestParam(required = false) String description,
                          @RequestParam(required = false) Long assigneeId,
                          @RequestParam Task.Priority priority,
                          @RequestParam(defaultValue = "TODO") Task.Status status,
                          @RequestParam(required = false) String startDate,
                          @RequestParam(required = false) String startTime,
                          @RequestParam(required = false) String dueDate,
                          @RequestParam(required = false) String dueTime,
                          @RequestParam(required = false) String attachmentName,
                          RedirectAttributes ra) {
        GroupDivision g = groupRepo.findById(groupId).orElse(null);
        if (g == null) return "redirect:/";
        if (title == null || title.isBlank()) {
            flash(ra, "Task title is required.");
            return "redirect:/groups/" + groupId;
        }
        Task t = new Task();
        t.setTitle(title.trim());
        t.setDescription(description);
        t.setAssignee(assigneeId != null ? memberRepo.findById(assigneeId).orElse(null) : null);
        t.setPriority(priority);
        t.setStatus(status);
        t.setStartDateTime(parseDateTime(startDate, startTime, null));
        t.setDueDateTime(parseDateTime(dueDate, dueTime));
        t.setAttachmentName(attachmentName);
        t.setGroup(g);
        taskRepo.save(t);
        flash(ra, "Task added to " + g.getName() + ".");
        return "redirect:/groups/" + groupId;
    }

    @PostMapping("/tasks/{id}/update")
    public String updateTask(@PathVariable Long id,
                             @RequestParam String title,
                             @RequestParam(required = false) String description,
                             @RequestParam(required = false) Long assigneeId,
                             @RequestParam Task.Priority priority,
                             @RequestParam Task.Status status,
                             @RequestParam(required = false) String startDate,
                             @RequestParam(required = false) String startTime,
                             @RequestParam(required = false) String dueDate,
                             @RequestParam(required = false) String dueTime,
                             @RequestParam(required = false) String attachmentName,
                             RedirectAttributes ra) {
        taskRepo.findById(id).ifPresent(t -> {
            t.setTitle(title.trim());
            t.setDescription(description);
            t.setAssignee(assigneeId != null ? memberRepo.findById(assigneeId).orElse(null) : null);
            t.setPriority(priority);
            t.setStatus(status);
            t.setStartDateTime(parseDateTime(startDate, startTime, null));
            t.setDueDateTime(parseDateTime(dueDate, dueTime));
            t.setAttachmentName(attachmentName);
            taskRepo.save(t);
            flash(ra, "Task updated.");
        });
        Task t = taskRepo.findById(id).orElse(null);
        return t != null ? "redirect:/groups/" + t.getGroup().getId() : "redirect:/";
    }

    @PostMapping("/tasks/{id}/status")
    public String setStatus(@PathVariable Long id, @RequestParam Task.Status status, RedirectAttributes ra) {
        taskRepo.findById(id).ifPresent(t -> {
            t.setStatus(status);
            taskRepo.save(t);
        });
        Task t = taskRepo.findById(id).orElse(null);
        return t != null ? "redirect:/groups/" + t.getGroup().getId() : "redirect:/";
    }

    @PostMapping("/tasks/{id}/delete")
    public String deleteTask(@PathVariable Long id, RedirectAttributes ra) {
        Task existing = taskRepo.findById(id).orElse(null);
        if (existing != null) {
            Long gid = existing.getGroup().getId();
            taskRepo.delete(existing);
            flash(ra, "Task deleted.");
            return "redirect:/groups/" + gid;
        }
        return "redirect:/";
    }

    // ---------- Job scope ----------

    @PostMapping("/groups/{id}/scopes")
    public String addScope(@PathVariable Long id, @RequestParam String description,
                           @RequestParam(required = false) Long assigneeId, RedirectAttributes ra) {
        groupRepo.findById(id).ifPresent(g -> {
            JobScope s = new JobScope(description.trim());
            s.setAssignee(assigneeId != null ? memberRepo.findById(assigneeId).orElse(null) : null);
            s.setGroup(g);
            jobScopeRepo.save(s);
        });
        flash(ra, "Responsibility added.");
        return "redirect:/groups/" + id;
    }

    @PostMapping("/scopes/{id}/toggle")
    public String toggleScope(@PathVariable Long id, RedirectAttributes ra) {
        jobScopeRepo.findById(id).ifPresent(s -> {
            s.setCompleted(!s.isCompleted());
            jobScopeRepo.save(s);
        });
        JobScope s = jobScopeRepo.findById(id).orElse(null);
        return s != null ? "redirect:/groups/" + s.getGroup().getId() : "redirect:/";
    }

    @PostMapping("/scopes/{id}/assign")
    public String assignScope(@PathVariable Long id, @RequestParam(required = false) Long assigneeId, RedirectAttributes ra) {
        jobScopeRepo.findById(id).ifPresent(s -> {
            s.setAssignee(assigneeId != null ? memberRepo.findById(assigneeId).orElse(null) : null);
            jobScopeRepo.save(s);
        });
        JobScope s = jobScopeRepo.findById(id).orElse(null);
        return s != null ? "redirect:/groups/" + s.getGroup().getId() : "redirect:/";
    }

    @PostMapping("/scopes/{id}/delete")
    public String deleteScope(@PathVariable Long id, RedirectAttributes ra) {
        JobScope existing = jobScopeRepo.findById(id).orElse(null);
        if (existing != null) {
            Long gid = existing.getGroup().getId();
            jobScopeRepo.delete(existing);
            flash(ra, "Responsibility removed.");
            return "redirect:/groups/" + gid;
        }
        return "redirect:/";
    }

    // ---------- Files ----------

    @PostMapping("/groups/{id}/files")
    public String uploadFile(@PathVariable Long id,
                             @RequestParam("file") MultipartFile file,
                             @RequestParam(defaultValue = "Other Documents") String category,
                             @RequestParam(required = false) String displayName,
                             RedirectAttributes ra) {
        GroupDivision g = groupRepo.findById(id).orElse(null);
        if (g == null) return "redirect:/";
        try {
            FileStorageService.StoredFile sf = storage.store(file);
            GroupFile gf = new GroupFile();
            String name = (displayName == null || displayName.isBlank())
                    ? sf.originalFileName() : FileStorageService.sanitize(displayName);
            gf.setDisplayName(name);
            gf.setOriginalFileName(sf.originalFileName());
            gf.setStoredFileName(sf.storedFileName());
            gf.setFileType(sf.fileType());
            gf.setFileSize(sf.size());
            gf.setCategory(category);
            gf.setGroup(g);
            fileRepo.save(gf);
            flash(ra, "File uploaded.");
        } catch (IllegalArgumentException e) {
            flash(ra, e.getMessage());
        } catch (IOException e) {
            flash(ra, "Upload failed: " + e.getMessage());
        }
        return "redirect:/groups/" + id;
    }

    @PostMapping("/files/{id}/rename")
    public String renameFile(@PathVariable Long id, @RequestParam String displayName, RedirectAttributes ra) {
        fileRepo.findById(id).ifPresent(f -> {
            f.setDisplayName(FileStorageService.sanitize(displayName));
            fileRepo.save(f);
            flash(ra, "File renamed.");
        });
        GroupFile f = fileRepo.findById(id).orElse(null);
        return f != null ? "redirect:/groups/" + f.getGroup().getId() : "redirect:/";
    }

    @PostMapping("/files/{id}/delete")
    public String deleteFile(@PathVariable Long id, RedirectAttributes ra) {
        GroupFile existing = fileRepo.findById(id).orElse(null);
        if (existing != null) {
            Long gid = existing.getGroup().getId();
            storage.delete(existing.getStoredFileName());
            fileRepo.delete(existing);
            flash(ra, "File deleted.");
            return "redirect:/groups/" + gid;
        }
        return "redirect:/";
    }

    @GetMapping("/files/{id}/download")
    public ResponseEntity<Resource> downloadFile(@PathVariable Long id) throws IOException {
        GroupFile f = fileRepo.findById(id).orElse(null);
        if (f == null) return ResponseEntity.notFound().build();
        Path path = storage.resolve(f.getStoredFileName());
        Resource resource = new UrlResource(path.toUri());
        if (!resource.exists() || !resource.isReadable()) {
            return ResponseEntity.notFound().build();
        }
        String downloadName = URLEncoder.encode(f.getDisplayName(), StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(f.getFileType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename*=UTF-8''" + downloadName)
                .body(resource);
    }

    @GetMapping("/files/{id}/preview")
    public ResponseEntity<Resource> previewFile(@PathVariable Long id) throws IOException {
        GroupFile f = fileRepo.findById(id).orElse(null);
        if (f == null || !f.isPreviewable()) return ResponseEntity.notFound().build();
        Path path = storage.resolve(f.getStoredFileName());
        Resource resource = new UrlResource(path.toUri());
        if (!resource.exists() || !resource.isReadable()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(f.getFileType()))
                .body(resource);
    }

    // ---------- Misc ----------

    private LocalDateTime parseDateTime(String date, String time) {
        return parseDateTime(date, time, "23:59");
    }

    private LocalDateTime parseDateTime(String date, String time, String defaultTime) {
        if (date == null || date.isBlank()) return null;
        String t = (time == null || time.isBlank()) ? defaultTime : time;
        try {
            return LocalDateTime.parse(date + "T" + t);
        } catch (Exception e) {
            return null;
        }
    }

    private List<String> fileCategories() {
        return List.of("Meeting Minutes", "Planning Documents", "Designs & Posters",
                "Budget & Finance", "Vendor Information", "Other Documents");
    }

    private java.util.Map<Long, List<GroupDivision>> groupsByEventMap(List<Event> events) {
        java.util.Map<Long, List<GroupDivision>> map = new java.util.LinkedHashMap<>();
        for (Event ev : events) {
            map.put(ev.getId(), groupRepo.findByEventIdOrderByNameAsc(ev.getId()));
        }
        return map;
    }
}

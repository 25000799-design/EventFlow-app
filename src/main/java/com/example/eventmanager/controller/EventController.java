package com.example.eventmanager.controller;

import com.example.eventmanager.model.Event;
import com.example.eventmanager.model.GroupDivision;
import com.example.eventmanager.model.GroupFile;
import com.example.eventmanager.model.JobScope;
import com.example.eventmanager.model.ShareLink;
import com.example.eventmanager.model.Task;
import com.example.eventmanager.model.TeamMember;
import com.example.eventmanager.model.User;
import com.example.eventmanager.repository.EventRepository;
import com.example.eventmanager.repository.GroupDivisionRepository;
import com.example.eventmanager.repository.GroupFileRepository;
import com.example.eventmanager.repository.JobScopeRepository;
import com.example.eventmanager.repository.ShareLinkRepository;
import com.example.eventmanager.repository.TaskRepository;
import com.example.eventmanager.repository.TeamMemberRepository;
import com.example.eventmanager.service.AccessService;
import com.example.eventmanager.service.AuthService;
import com.example.eventmanager.service.FileStorageService;
import com.example.eventmanager.service.ShareLinkService;
import jakarta.servlet.http.HttpServletRequest;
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
    private final AuthService auth;
    private final AccessService access;
    private final ShareLinkService shareLinks;
    private final ShareLinkRepository shareRepo;

    public EventController(EventRepository eventRepo, GroupDivisionRepository groupRepo,
                           TaskRepository taskRepo, TeamMemberRepository memberRepo,
                           JobScopeRepository jobScopeRepo, GroupFileRepository fileRepo,
                           FileStorageService storage, AuthService auth, AccessService access,
                           ShareLinkService shareLinks, ShareLinkRepository shareRepo) {
        this.eventRepo = eventRepo;
        this.groupRepo = groupRepo;
        this.taskRepo = taskRepo;
        this.memberRepo = memberRepo;
        this.jobScopeRepo = jobScopeRepo;
        this.fileRepo = fileRepo;
        this.storage = storage;
        this.auth = auth;
        this.access = access;
        this.shareLinks = shareLinks;
        this.shareRepo = shareRepo;
    }

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    // ---------- Helpers ----------

    /**
     * Share state for the page header: whether the viewer owns this event,
     * their display name, and the active invite link (owners only).
     */
    private void viewerModel(HttpServletRequest request, Event event, Model model) {
        User user = auth.currentUser(request).orElse(null);
        boolean owner = event != null && user != null && event.getOwner() != null
                && event.getOwner().getId().equals(user.getId());
        model.addAttribute("viewer", user);
        model.addAttribute("isOwner", owner);
        // Guests (share-link editors) expose their temporary session display name.
        model.addAttribute("guestName", owner ? null : access.guestName(request));
        model.addAttribute("ownerName", event != null && event.getOwner() != null ? event.getOwner().getUsername() : null);
        model.addAttribute("activeShareLink", owner ? shareLinks.activeLink(event.getId()).orElse(null) : null);
        model.addAttribute("baseUrl", request.getScheme() + "://" + request.getServerName()
                + (request.getServerPort() == 80 || request.getServerPort() == 443 ? "" : ":" + request.getServerPort()));
    }

    /**
     * Events visible to the current viewer: everything they own, plus events
     * shared with them via a live invite link. Owners see their own first.
     */
    private List<Event> visibleEvents(HttpServletRequest request) {
        List<Event> result = new ArrayList<>();
        User user = auth.currentUser(request).orElse(null);
        if (user != null) {
            result.addAll(eventRepo.findByOwnerOrderByCreatedAtDesc(user));
        }
        jakarta.servlet.http.HttpSession session = request.getSession(false);
        Long sharedEventId = session == null ? null
                : (Long) session.getAttribute(AccessService.SESSION_SHARE_EVENT_ID);
        if (sharedEventId != null && access.canAccessEvent(sharedEventId, request)) {
            eventRepo.findById(sharedEventId).ifPresent(ev -> {
                if (!result.stream().anyMatch(e -> e.getId().equals(ev.getId()))) result.add(ev);
            });
        }
        return result;
    }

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

    /** Event status: completed (all tasks done or date passed), live (date in future), upcoming otherwise. */
    private String eventStatus(Event ev, List<Task> tasks) {
        if (ev.getEventDate() == null) return "upcoming";
        if (ev.getEventDate().isBefore(LocalDate.now())) return "completed";
        if (!tasks.isEmpty() && tasks.stream().allMatch(t -> t.getStatus() == Task.Status.DONE)) return "completed";
        return tasks.stream().anyMatch(t -> t.getStatus() == Task.Status.IN_PROGRESS) ? "live" : "upcoming";
    }

    /** Sidebar shared model: event status dots and group counts per event. */
    private void sidebarModel(Model model, List<Event> events) {
        java.util.Map<Long, String> status = new java.util.LinkedHashMap<>();
        java.util.Map<Long, Long> counts = new java.util.LinkedHashMap<>();
        java.util.Map<Long, List<GroupDivision>> groupsByEvent = new java.util.LinkedHashMap<>();
        for (Event ev : events) {
            status.put(ev.getId(), eventStatus(ev, taskRepo.findByGroupEventIdOrderByDueDateTimeAsc(ev.getId())));
            List<GroupDivision> gs = groupRepo.findByEventIdOrderByNameAsc(ev.getId());
            counts.put(ev.getId(), (long) gs.size());
            groupsByEvent.put(ev.getId(), gs);
        }
        model.addAttribute("events", events);
        model.addAttribute("eventStatus", status);
        model.addAttribute("groupCounts", counts);
        model.addAttribute("groupsByEvent", groupsByEvent);
    }

    /** Calendar date for a task: due date if set, else start date, else null. */
    private java.time.LocalDate calendarDate(Task t) {
        if (t.getDueDateTime() != null) return t.getDueDateTime().toLocalDate();
        if (t.getStartDateTime() != null) return t.getStartDateTime().toLocalDate();
        return null;
    }

    /** Calendar grid model for a month (Sunday-first). */
    private void calendarModel(Model model, String month, List<Task> tasks) {
        java.time.YearMonth calMonth;
        try {
            calMonth = (month == null || month.isBlank()) ? java.time.YearMonth.now() : java.time.YearMonth.parse(month);
        } catch (Exception e) {
            calMonth = java.time.YearMonth.now();
        }
        java.util.Map<java.time.LocalDate, List<Task>> byDate = new java.util.LinkedHashMap<>();
        for (Task t : tasks) {
            java.time.LocalDate cd = calendarDate(t);
            if (cd == null) continue;
            byDate.computeIfAbsent(cd, k -> new ArrayList<>()).add(t);
        }
        record CalDay(java.time.LocalDate date, List<Task> dueTasks) {}
        List<CalDay> calendarDays = new ArrayList<>();
        int leadingBlanks = calMonth.atDay(1).getDayOfWeek().getValue() % 7;
        for (int i = 0; i < leadingBlanks; i++) calendarDays.add(new CalDay(null, List.of()));
        for (java.time.LocalDate d = calMonth.atDay(1); !d.isAfter(calMonth.atEndOfMonth()); d = d.plusDays(1)) {
            calendarDays.add(new CalDay(d, byDate.getOrDefault(d, List.of())));
        }
        model.addAttribute("calendarDays", calendarDays);
        model.addAttribute("calMonth", calMonth);
        model.addAttribute("today", LocalDate.now());
    }

    // ---------- Landing page: all events ----------

    @GetMapping("/")
    public String eventsHome(HttpServletRequest request, Model model) {
        // Guests only ever work on their invited event — send them straight there.
        if (auth.currentUser(request).isEmpty()) {
            jakarta.servlet.http.HttpSession guestSession = request.getSession(false);
            Long invited = guestSession == null ? null
                    : (Long) guestSession.getAttribute(AccessService.SESSION_SHARE_EVENT_ID);
            if (invited != null && access.canAccessEvent(invited, request)) {
                return "redirect:/events/" + invited;
            }
        }
        List<Event> events = visibleEvents(request);
        record EventCard(Event event, String status, String countdown, long tasks, long done,
                         long members, long divisions, int pct, long overdue, int daysToGo) {}
        List<EventCard> cards = new ArrayList<>();
        for (Event ev : events) {
            List<Task> tasks = taskRepo.findByGroupEventIdOrderByDueDateTimeAsc(ev.getId());
            long done = tasks.stream().filter(t -> t.getStatus() == Task.Status.DONE).count();
            long overdue = tasks.stream().filter(Task::isOverdue).count();
            List<GroupDivision> groups = groupRepo.findByEventIdOrderByNameAsc(ev.getId());
            long members = groups.stream().mapToLong(g -> g.getMembers().size()).sum();
            int pct = tasks.isEmpty() ? 0 : (int) (done * 100 / tasks.size());
            int days = ev.getEventDate() == null ? Integer.MIN_VALUE
                    : (int) java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(), ev.getEventDate());
            cards.add(new EventCard(ev, eventStatus(ev, tasks), countdown(ev), tasks.size(), done,
                    members, groups.size(), pct, overdue, days));
        }
        long totalTasks = cards.stream().mapToLong(EventCard::tasks).sum();
        long totalDone = cards.stream().mapToLong(EventCard::done).sum();
        long totalOverdue = cards.stream().mapToLong(EventCard::overdue).sum();
        model.addAttribute("cards", cards);
        model.addAttribute("totalTasks", totalTasks);
        model.addAttribute("totalDone", totalDone);
        model.addAttribute("totalOverdue", totalOverdue);
        sidebarModel(model, events);
        viewerModel(request, null, model);
        model.addAttribute("page", "events");
        model.addAttribute("activeEventId", (Long) null);
        model.addAttribute("activeGroupId", (Long) null);
        return "events";
    }

    // ---------- Dashboard ----------

    @GetMapping("/events/{id}")
    public String dashboard(@PathVariable Long id, HttpServletRequest request, Model model) {
        List<Event> events = visibleEvents(request);
        Event current = eventRepo.findById(id).orElse(null);
        if (current == null) return "redirect:/";
        sidebarModel(model, events);
        model.addAttribute("activeEventId", current.getId());
        model.addAttribute("activeGroupId", (Long) null);
        model.addAttribute("page", "dashboard");
        viewerModel(request, current, model);
        List<GroupDivision> groups = groupRepo.findByEventIdOrderByNameAsc(current.getId());
        List<Task> tasks = taskRepo.findByGroupEventIdOrderByDueDateTimeAsc(current.getId());

        long done = tasks.stream().filter(t -> t.getStatus() == Task.Status.DONE).count();
        long inProgress = tasks.stream().filter(t -> t.getStatus() == Task.Status.IN_PROGRESS).count();
        long todo = tasks.stream().filter(t -> t.getStatus() == Task.Status.TODO).count();
        long overdue = tasks.stream().filter(Task::isOverdue).count();
        long members = groups.stream().mapToLong(g -> g.getMembers().size()).sum();
        int pct = tasks.isEmpty() ? 0 : (int) (done * 100 / tasks.size());
        int daysToGo = current.getEventDate() == null ? Integer.MIN_VALUE
                : (int) java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(), current.getEventDate());

        // Important tasks: ranked overdue-high > high > medium > low
        List<Task> important = tasks.stream()
                .filter(t -> t.getStatus() != Task.Status.DONE)
                .sorted(Comparator.comparingInt(Task::importanceRank)
                        .thenComparing(t -> t.getDueDateTime() == null
                                ? LocalDateTime.MAX : t.getDueDateTime()))
                .limit(8)
                .toList();

        // Upcoming deadlines (not done, soonest due), and overdue list
        List<Task> upcoming = tasks.stream()
                .filter(t -> t.getStatus() != Task.Status.DONE && t.getDueDateTime() != null)
                .sorted(Comparator.comparing(Task::getDueDateTime))
                .limit(6)
                .toList();
        List<Task> overdueTasks = tasks.stream()
                .filter(Task::isOverdue)
                .sorted(Comparator.comparing(Task::getDueDateTime))
                .toList();

        // Group stats
        record GroupStat(GroupDivision group, long tasks, long done, long members, int pct, String initials) {}
        List<GroupStat> groupStats = groups.stream().map(g -> {
            List<Task> gt = g.getTasks();
            long d = gt.stream().filter(t -> t.getStatus() == Task.Status.DONE).count();
            int gp = gt.isEmpty() ? 0 : (int) (d * 100 / gt.size());
            String ini = g.getMembers().stream()
                    .map(m -> m.getName().replaceAll("[^A-Za-z ]", "").trim().isEmpty() ? "  "
                            : m.getName().trim().substring(0, Math.min(2, m.getName().trim().length())).toUpperCase())
                    .collect(java.util.stream.Collectors.joining(" "));
            return new GroupStat(g, gt.size(), d, g.getMembers().size(), gp, ini);
        }).toList();

        model.addAttribute("currentEvent", current);
        model.addAttribute("eventStatusStr", eventStatus(current, tasks));
        model.addAttribute("groups", groups);
        model.addAttribute("tasks", tasks);
        model.addAttribute("importantTasks", important);
        model.addAttribute("upcomingTasks", upcoming);
        model.addAttribute("overdueTasks", overdueTasks);
        model.addAttribute("groupStats", groupStats);
        model.addAttribute("daysToGo", daysToGo);
        model.addAttribute("memberCount", members);
        model.addAttribute("doneCount", done);
        model.addAttribute("inProgressCount", inProgress);
        model.addAttribute("todoCount", todo);
        model.addAttribute("overdueCount", overdue);
        model.addAttribute("totalCount", tasks.size());
        model.addAttribute("completionPct", pct);
        model.addAttribute("dtFmt", DT_FMT);
        return "dashboard";
    }

    // ---------- Gantt chart ----------

    @GetMapping("/events/{id}/gantt")
    public String gantt(@PathVariable Long id,
                        @RequestParam(required = false) Long division,
                        HttpServletRequest request, Model model) {
        Event event = eventRepo.findById(id).orElse(null);
        if (event == null) return "redirect:/";

        List<GroupDivision> groups = groupRepo.findByEventIdOrderByNameAsc(id);
        List<Task> tasks = taskRepo.findByGroupEventIdOrderByDueDateTimeAsc(id);

        // division filter
        List<Task> shown = (division == null) ? tasks
                : tasks.stream().filter(t -> t.getGroup().getId().equals(division)).toList();
        List<GroupDivision> shownGroups = (division == null) ? groups
                : groups.stream().filter(g -> g.getId().equals(division)).toList();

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
                .orElse(LocalDateTime.MIN);
        // the timeline always reaches the event's own date, plus a small tail
        // after the last due date so the final month renders fully
        if (event.getEventDate() != null) {
            LocalDateTime evEnd = event.getEventDate().atTime(23, 59);
            if (evEnd.isAfter(max)) max = evEnd;
        }
        max = max.plusDays(4);
        if (!min.isBefore(max)) max = min.plusDays(7);
        long totalDays = Math.max(1, Duration.between(min, max).toDays());

        // Fixed-scale timeline: pixels per day, so far tasks never squeeze the chart.
        // The track scrolls horizontally; each month header cell is a real-width block.
        final int PX_PER_DAY = 26;
        int trackWidthPx = (int) (totalDays * PX_PER_DAY);

        // One coloured segment per run of days, per task:
        //   yellow = active (start .. day before due)
        //   red    = overdue (due .. day before completion, while incomplete or completed late)
        //   green  = completed (completion date onward — bar stops there)
        // Days before start render no bar.
        record Segment(int leftPx, int widthPx, String color) {}
        record GanttTask(Task task, LocalDateTime start, LocalDateTime end, List<Segment> segments) {}
        LocalDate today = LocalDate.now();
        List<GanttTask> bars = new ArrayList<>();
        for (Task t : shown) {
            LocalDateTime startLdt = t.chartStart();
            LocalDateTime endLdt = t.getDueDateTime();
            if (startLdt == null && endLdt == null) continue;
            if (startLdt == null) startLdt = min;
            if (endLdt == null) endLdt = max;
            if (endLdt.isBefore(startLdt)) {
                LocalDateTime tmp = startLdt;
                startLdt = endLdt;
                endLdt = tmp;
            }
            LocalDate startDay = startLdt.toLocalDate();
            LocalDate dueDay = endLdt.toLocalDate();
            LocalDate completionDay = t.getCompletedAt();
            boolean done = t.getStatus() == Task.Status.DONE && completionDay != null;

            // incomplete tasks only colour days that have actually happened (up to today);
            // completed tasks colour from start to the recorded completion date.
            LocalDate lastDay = done ? completionDay : today;

            // walk day by day, grouping consecutive same-colour days into segments
            List<Segment> segments = new ArrayList<>();
            String currentColor = null;
            int runStart = 0;
            for (LocalDate d = startDay; !d.isAfter(lastDay); d = d.plusDays(1)) {
                String color;
                if (done && !d.isBefore(completionDay)) {
                    color = "green";                       // completed: green from completion date
                } else if (!d.isBefore(dueDay)) {
                    color = "red";                         // due date reached, still not completed
                } else {
                    color = "yellow";                      // active window
                }
                int dayIndex = (int) java.time.temporal.ChronoUnit.DAYS.between(min.toLocalDate(), d);
                int px = (int) (dayIndex * PX_PER_DAY);
                if (currentColor == null) {
                    currentColor = color;
                    runStart = px;
                } else if (!color.equals(currentColor)) {
                    segments.add(new Segment(runStart, px - runStart, currentColor));
                    currentColor = color;
                    runStart = px;
                }
            }
            if (currentColor != null) {
                int endPx = (int) (java.time.temporal.ChronoUnit.DAYS.between(min.toLocalDate(), lastDay) + 1) * PX_PER_DAY;
                segments.add(new Segment(runStart, Math.max(PX_PER_DAY, endPx - runStart), currentColor));
            }
            // nothing has happened yet (starts in the future, or due already but not started?
            // a task with no elapsed days gets no bar)
            bars.add(new GanttTask(t, startLdt, endLdt, segments));
        }

        // month header cells at true pixel widths; first cell starts at day 0
        // day-level ticks: a number for every day, rendered in a slim row under the months
        record MonthCell(String label, int leftPx, int widthPx) {}
        List<MonthCell> monthCells = new ArrayList<>();
        record DayTick(String label, int leftPx, boolean isToday) {}
        List<DayTick> dayTicks = new ArrayList<>();
        java.time.LocalDate cursor = min.toLocalDate().withDayOfMonth(1);
        while (!cursor.isAfter(max.toLocalDate())) {
            java.time.LocalDate cellStart = cursor.isBefore(min.toLocalDate()) ? min.toLocalDate() : cursor;
            java.time.LocalDate nextMonth = cursor.plusMonths(1).withDayOfMonth(1);
            java.time.LocalDate cellEnd = nextMonth.isAfter(max.toLocalDate()) ? max.toLocalDate()
                    : nextMonth.minusDays(1);
            long fromMin = Duration.between(min.toLocalDate().atStartOfDay(), cellStart.atStartOfDay()).toDays();
            long cellDays = Duration.between(cellStart.atStartOfDay(), cellEnd.plusDays(1).atStartOfDay()).toDays();
            int leftPx = (int) (fromMin * PX_PER_DAY);
            int widthPx = (int) (cellDays * PX_PER_DAY);
            boolean isFinalMonth = nextMonth.isAfter(max.toLocalDate());
            if (widthPx >= 40 || isFinalMonth) {  // skip slivers, but always label the last month
                monthCells.add(new MonthCell(cursor.getMonth().getDisplayName(
                        java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH) + " " + cursor.getYear(), leftPx, widthPx));
            }
            cursor = nextMonth;
        }
        // day numbers across the full timeline (26px per day fits every day)
        for (java.time.LocalDate d = min.toLocalDate(); !d.isAfter(max.toLocalDate()); d = d.plusDays(1)) {
            int px = (int) (java.time.temporal.ChronoUnit.DAYS.between(min.toLocalDate(), d) * PX_PER_DAY);
            dayTicks.add(new DayTick(String.valueOf(d.getDayOfMonth()), px, d.equals(today)));
        }

        int todayPx = -1;
        if (!now.isBefore(min) && !now.isAfter(max)) {
            todayPx = (int) (Duration.between(min, now).toDays() * PX_PER_DAY);
        }

        sidebarModel(model, visibleEvents(request));
        model.addAttribute("event", event);
        model.addAttribute("activeEventId", event.getId());
        model.addAttribute("activeGroupId", (Long) null);
        viewerModel(request, event, model);
        model.addAttribute("page", "gantt");
        model.addAttribute("groups", shownGroups);
        model.addAttribute("allGroups", groups);
        java.util.Map<Long, Long> groupTaskCounts = new java.util.LinkedHashMap<>();
        for (GroupDivision g : shownGroups) {
            groupTaskCounts.put(g.getId(), shown.stream()
                    .filter(t -> t.getGroup().getId().equals(g.getId())).count());
        }
        model.addAttribute("groupTaskCounts", groupTaskCounts);
        model.addAttribute("division", division);
        model.addAttribute("bars", bars);
        model.addAttribute("minDate", min);
        model.addAttribute("maxDate", max);
        model.addAttribute("monthCells", monthCells);
        model.addAttribute("dayTicks", dayTicks);
        model.addAttribute("todayPx", todayPx);
        model.addAttribute("trackWidthPx", trackWidthPx);
        model.addAttribute("pxPerDay", PX_PER_DAY);
        model.addAttribute("dtFmt", DT_FMT);
        return "gantt";
    }

    // ---------- Event calendar (Month / Week / List) ----------

    @GetMapping("/events/{id}/calendar")
    public String eventCalendar(@PathVariable Long id,
                                @RequestParam(defaultValue = "month") String view,
                                @RequestParam(required = false) String month,
                                HttpServletRequest request, Model model) {
        Event event = eventRepo.findById(id).orElse(null);
        if (event == null) return "redirect:/";

        List<Task> tasks = taskRepo.findByGroupEventIdOrderByDueDateTimeAsc(id);

        // week cursor: start on Sunday of the current or given week
        LocalDate weekStart;
        if (month != null && month.matches("\\d{4}-\\d{2}-\\d{2}")) {
            try { weekStart = java.time.LocalDate.parse(month); } catch (Exception e) { weekStart = LocalDate.now(); }
        } else if (month != null && month.matches("\\d{4}-\\d{2}")) {
            try { weekStart = java.time.YearMonth.parse(month).atDay(1); } catch (Exception e) { weekStart = LocalDate.now(); }
        } else {
            weekStart = LocalDate.now();
        }
        weekStart = weekStart.minusDays(weekStart.getDayOfWeek().getValue() % 7);

        if (view.equals("week")) {
            record WeekDay(LocalDate date, List<Task> dueTasks) {}
            List<WeekDay> weekDays = new ArrayList<>();
            for (int i = 0; i < 7; i++) {
                LocalDate d = weekStart.plusDays(i);
                List<Task> dt = tasks.stream()
                        .filter(t -> calendarDate(t) != null && calendarDate(t).equals(d))
                        .toList();
                weekDays.add(new WeekDay(d, dt));
            }
            model.addAttribute("weekDays", weekDays);
            model.addAttribute("weekStart", weekStart);
            model.addAttribute("weekEnd", weekStart.plusDays(6));
        } else if (view.equals("list")) {
            model.addAttribute("listTasks", tasks.stream()
                    .filter(t -> calendarDate(t) != null)
                    .sorted(Comparator.comparing(t -> t.getDueDateTime() != null ? t.getDueDateTime() : t.getStartDateTime()))
                    .toList());
        } else {
            calendarModel(model, (month != null && month.matches("\\d{4}-\\d{2}")) ? month : null, tasks);
            // show month cursor in week mode too
        }
        if (view.equals("week")) {
            model.addAttribute("calMonth", java.time.YearMonth.from(weekStart.plusDays(3)));
        } else if (view.equals("list")) {
            model.addAttribute("calMonth", java.time.YearMonth.now());
        }

        sidebarModel(model, visibleEvents(request));
        model.addAttribute("event", event);
        model.addAttribute("activeEventId", event.getId());
        model.addAttribute("activeGroupId", (Long) null);
        viewerModel(request, event, model);
        model.addAttribute("page", "calendar");
        model.addAttribute("view", view);
        model.addAttribute("today", LocalDate.now());
        model.addAttribute("dtFmt", DT_FMT);
        return "calendar";
    }

    // ---------- Timeline sheet view (copyable to Google Sheets) ----------

    @GetMapping("/events/{id}/sheet")
    public String timelineSheet(@PathVariable Long id, HttpServletRequest request, Model model) {
        Event event = eventRepo.findById(id).orElse(null);
        if (event == null) return "redirect:/";
        List<Task> tasks = taskRepo.findByGroupEventIdOrderByDueDateTimeAsc(id)
                .stream()
                .filter(t -> t.getDueDateTime() != null)
                .sorted(Comparator.comparing(Task::getDueDateTime))
                .toList();
        sidebarModel(model, visibleEvents(request));
        model.addAttribute("event", event);
        model.addAttribute("activeEventId", event.getId());
        model.addAttribute("activeGroupId", (Long) null);
        viewerModel(request, event, model);
        model.addAttribute("page", "sheet");
        model.addAttribute("tasks", tasks);
        model.addAttribute("dtFmt", DT_FMT);
        model.addAttribute("eventDateIso", event.getEventDate() != null
                ? event.getEventDate().format(DateTimeFormatter.ofPattern("yyyy-MM-dd")) : "");
        // JSON payload for the copy-to-sheets script
        record SheetTask(String division, String task, String pic, String status, String statusLabel,
                         String start, String due, String completedAt) {}
        DateTimeFormatter isoDate = DateTimeFormatter.ofPattern("yyyy-MM-dd");
        List<SheetTask> sheetTasks = tasks.stream().map(t -> new SheetTask(
                t.getGroup().getName(),
                t.getTitle(),
                t.getAssignee() != null ? t.getAssignee().getName() : "Unassigned",
                t.getStatus().name(),
                t.getStatus() == Task.Status.DONE ? "Complete"
                        : (t.getStatus() == Task.Status.IN_PROGRESS ? "On-going" : "Not started"),
                t.getStartDateTime() != null ? t.getStartDateTime().format(isoDate) : "",
                t.getDueDateTime() != null ? t.getDueDateTime().format(isoDate) : "",
                t.getCompletedAt() != null ? t.getCompletedAt().format(isoDate) : ""
        )).toList();
        try {
            String json = new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(sheetTasks);
            model.addAttribute("tasksJson", json);
        } catch (Exception e) {
            model.addAttribute("tasksJson", "[]");
        }
        return "sheet";
    }

    // ---------- Group dashboard ----------

    @GetMapping("/groups/{id}")
    public String groupDashboard(@PathVariable Long id,
                                 @RequestParam(defaultValue = "all") String filter,
                                 @RequestParam(defaultValue = "due") String sort,
                                 @RequestParam(required = false) String month,
                                 @RequestParam(name = "toast", required = false) String toastParam,
                                 HttpServletRequest request, Model model) {
        GroupDivision group = groupRepo.findById(id).orElse(null);
        if (group == null) return "redirect:/";
        Event event = group.getEvent();
        if (toastParam != null && !toastParam.isBlank()) model.addAttribute("toast", toastParam);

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
        calendarModel(model, month, allTasks);

        model.addAttribute("group", group);
        model.addAttribute("event", event);
        model.addAttribute("events", visibleEvents(request));
        model.addAttribute("groupsByEvent", groupsByEventMap(visibleEvents(request)));
        model.addAttribute("activeEventId", event.getId());
        model.addAttribute("activeGroupId", group.getId());
        viewerModel(request, event, model);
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
        return "group";
    }

    // ---------- Event CRUD ----------

    @PostMapping("/events")
    public String createEvent(@RequestParam String name,
                              @RequestParam(required = false)
                              @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) LocalDate eventDate,
                              @RequestParam(required = false) String venue,
                              @RequestParam(required = false) String description,
                              HttpServletRequest request,
                              RedirectAttributes ra) {
        User owner = auth.currentUser(request).orElse(null);
        if (owner == null) {
            // Guest editors (share-link grant, no account) can't create events.
            jakarta.servlet.http.HttpSession guestSession = request.getSession(false);
            Long invited = guestSession == null ? null
                    : (Long) guestSession.getAttribute(AccessService.SESSION_SHARE_EVENT_ID);
            flash(ra, "Only registered event managers can create events.");
            return invited != null ? "redirect:/events/" + invited : "redirect:/login";
        }
        if (name == null || name.isBlank()) {
            flash(ra, "Event name is required.");
            return "redirect:/";
        }
        Event e = new Event(name.trim(), eventDate, description);
        e.setVenue(venue);
        e.setOwner(owner);
        eventRepo.save(e);
        flash(ra, "Event '" + name + "' created. Add divisions to start planning.");
        return "redirect:/events/" + e.getId();
    }

    @PostMapping("/events/{id}/edit")
    public String editEvent(@PathVariable Long id,
                            @RequestParam String name,
                            @RequestParam(required = false)
                            @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) LocalDate eventDate,
                            @RequestParam(required = false) String venue,
                            @RequestParam(required = false) String description,
                            HttpServletRequest request,
                            RedirectAttributes ra) {
        if (!access.canAccessEvent(id, request)) return "redirect:/";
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
    @org.springframework.transaction.annotation.Transactional
    public String deleteEvent(@PathVariable Long id, HttpServletRequest request, RedirectAttributes ra) {
        // Only the owner may delete an event, even with a valid edit link.
        if (!access.isOwnerOfEvent(id, request)) {
            flash(ra, "Only the event creator can delete this event.");
            return "redirect:/";
        }
        Event e = eventRepo.findById(id).orElse(null);
        if (e != null) {
            for (GroupDivision g : groupRepo.findByEventIdOrderByNameAsc(id)) {
                deleteGroupContents(g);
            }
            // Cut off every guest immediately: their session grant re-validates
            // its link id per request, so removing the rows ends access.
            shareRepo.deleteByEventId(id);
            eventRepo.delete(e);
        }
        flash(ra, "Event deleted.");
        return "redirect:/";
    }

    /** Deletes everything under a group (files on disk + task/scope/member/file rows). */
    private void deleteGroupContents(GroupDivision g) {
        for (GroupFile f : g.getFiles()) {
            storage.delete(f.getStoredFileName());
        }
        // Scopes and tasks reference members (assignee FK) — clear before deleting members.
        for (JobScope s : jobScopeRepo.findByGroupIdOrderByCompletedAscIdAsc(g.getId())) {
            s.setAssignee(null);
        }
        jobScopeRepo.deleteAll(jobScopeRepo.findByGroupIdOrderByCompletedAscIdAsc(g.getId()));
        for (Task t : taskRepo.findByGroupId(g.getId())) {
            t.setAssignee(null);
        }
        taskRepo.deleteAll(taskRepo.findByGroupId(g.getId()));
        fileRepo.deleteAll(fileRepo.findByGroupIdOrderByUploadedAtDesc(g.getId()));
        // Group.leader points at a member — null it before members go.
        g.setLeader(null);
        groupRepo.saveAndFlush(g);
        memberRepo.deleteAll(g.getMembers());
        groupRepo.delete(g);
        groupRepo.flush();
    }

    // ---------- Share links (Canva-style invites) ----------

    /** Generates (or regenerates) the invite link for an event. Owner only. */
    @PostMapping("/events/{id}/share")
    public String createShareLink(@PathVariable Long id, HttpServletRequest request, RedirectAttributes ra) {
        return shareLinks.createLink(id, auth.currentUser(request).orElse(null))
                .map(link -> {
                    flash(ra, "New sharing link created — anyone with it can edit this event.");
                    return "redirect:/events/" + id;
                })
                .orElseGet(() -> {
                    flash(ra, "Only the event creator can manage sharing.");
                    return "redirect:/events/" + id;
                });
    }

    /** Revokes an invite link. Old links stop working immediately. Owner only. */
    @PostMapping("/share/{linkId}/revoke")
    public String revokeShareLink(@PathVariable Long linkId, HttpServletRequest request, RedirectAttributes ra) {
        return shareLinks.revokeLink(linkId, auth.currentUser(request).orElse(null))
                .map(eventId -> {
                    flash(ra, "Sharing link revoked — it can no longer be used.");
                    return "redirect:/events/" + eventId;
                })
                .orElse("redirect:/");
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
            deleteGroupContents(g);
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
                            @RequestParam(required = false) String nickname,
                            @RequestParam(defaultValue = "c1") String color,
                            RedirectAttributes ra) {
        groupRepo.findById(id).ifPresent(g -> {
            TeamMember m = new TeamMember(name.trim(), role);
            m.setContact(contact);
            if (nickname != null && !nickname.isBlank()) m.setNickname(nickname.trim());
            if (color != null && color.matches("c[1-5]")) m.setColor(color);
            m.setGroup(g);
            memberRepo.save(m);
        });
        flash(ra, "Member added.");
        return "redirect:/groups/" + id;
    }

    @PostMapping("/members/{id}/edit")
    public String editMember(@PathVariable Long id,
                             @RequestParam String name,
                             @RequestParam(required = false) String role,
                             @RequestParam(required = false) String contact,
                             @RequestParam(required = false) String nickname,
                             @RequestParam(required = false) String color,
                             RedirectAttributes ra) {
        TeamMember m = memberRepo.findById(id).orElse(null);
        if (m != null) {
            m.setName(name.trim());
            m.setRole(role);
            m.setContact(contact);
            m.setNickname((nickname != null && !nickname.isBlank()) ? nickname.trim() : null);
            if (color != null && color.matches("c[1-5]")) m.setColor(color);
            memberRepo.save(m);
            flash(ra, "Member updated.");
            return "redirect:/groups/" + m.getGroup().getId();
        }
        return "redirect:/";
    }

    @PostMapping("/members/{id}/delete")
    public String deleteMember(@PathVariable Long id, RedirectAttributes ra) {
        TeamMember m = memberRepo.findById(id).orElse(null);
        if (m == null) return "redirect:/";
        Long gid = m.getGroup().getId();
        // unassign from job scopes (FK would block deletion otherwise)
        for (JobScope s : jobScopeRepo.findByGroupIdOrderByCompletedAscIdAsc(gid)) {
            if (s.getAssignee() != null && s.getAssignee().getId().equals(id)) {
                s.setAssignee(null);
                jobScopeRepo.save(s);
            }
        }
        // unassign from tasks (same FK reason)
        for (Task t : taskRepo.findByGroupId(gid)) {
            if (t.getAssignee() != null && t.getAssignee().getId().equals(id)) {
                t.setAssignee(null);
                taskRepo.save(t);
            }
        }
        if (m.getGroup().getLeader() != null && m.getGroup().getLeader().getId().equals(id)) {
            m.getGroup().setLeader(null);
            groupRepo.save(m.getGroup());
        }
        memberRepo.delete(m);
        flash(ra, "Member removed. Their tasks are now unassigned.");
        return "redirect:/groups/" + gid;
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
        LocalDateTime start = parseDateTime(startDate, startTime, "09:00");
        LocalDateTime due = parseDateTime(dueDate, dueTime);
        String dateError = validateDateOrder(start, due);
        if (dateError != null) {
            flash(ra, dateError);
            return "redirect:/groups/" + groupId;
        }
        Task t = new Task();
        t.setTitle(title.trim());
        t.setDescription(description);
        t.setAssignee(assigneeId != null ? memberRepo.findById(assigneeId).orElse(null) : null);
        t.setPriority(priority);
        t.setStatus(status);
        t.setStartDateTime(start);
        t.setDueDateTime(due);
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
        Task existing = taskRepo.findById(id).orElse(null);
        if (existing == null) return "redirect:/";
        LocalDateTime start = parseDateTime(startDate, startTime, "09:00");
        LocalDateTime due = parseDateTime(dueDate, dueTime);
        String dateError = validateDateOrder(start, due);
        if (dateError != null) {
            flash(ra, dateError);
            return "redirect:/groups/" + existing.getGroup().getId();
        }
        existing.setTitle(title.trim());
        existing.setDescription(description);
        existing.setAssignee(assigneeId != null ? memberRepo.findById(assigneeId).orElse(null) : null);
        existing.setPriority(priority);
        existing.setStatus(status);
        // keep completion date in sync when status is set via the edit form
        if (status == Task.Status.DONE) {
            if (existing.getCompletedAt() == null) existing.setCompletedAt(LocalDate.now());
        } else {
            existing.setCompletedAt(null);
        }
        existing.setStartDateTime(start);
        existing.setDueDateTime(due);
        existing.setAttachmentName(attachmentName);
        taskRepo.save(existing);
        flash(ra, "Task updated.");
        return "redirect:/groups/" + existing.getGroup().getId();
    }

    @PostMapping("/tasks/{id}/status")
    public String setStatus(@PathVariable Long id, @RequestParam Task.Status status, RedirectAttributes ra) {
        taskRepo.findById(id).ifPresent(t -> {
            t.setStatus(status);
            // record/clear the completion date with the checkbox state
            if (status == Task.Status.DONE) {
                if (t.getCompletedAt() == null) t.setCompletedAt(LocalDate.now());
            } else {
                t.setCompletedAt(null);
            }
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

    /** Returns an error message if start is after due (both present), else null. */
    private String validateDateOrder(LocalDateTime start, LocalDateTime due) {
        if (start != null && due != null && start.isAfter(due)) {
            return "Start date can't be after the due date — task not saved.";
        }
        return null;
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

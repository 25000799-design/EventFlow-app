package com.example.eventmanager.config;

import com.example.eventmanager.model.Event;
import com.example.eventmanager.model.GroupDivision;
import com.example.eventmanager.model.JobScope;
import com.example.eventmanager.model.Task;
import com.example.eventmanager.model.TeamMember;
import com.example.eventmanager.model.User;
import com.example.eventmanager.repository.EventRepository;
import com.example.eventmanager.repository.GroupDivisionRepository;
import com.example.eventmanager.repository.JobScopeRepository;
import com.example.eventmanager.repository.TaskRepository;
import com.example.eventmanager.repository.TeamMemberRepository;
import com.example.eventmanager.repository.UserRepository;
import com.example.eventmanager.service.AuthService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Component
public class SampleDataInitializer implements CommandLineRunner {

    private final EventRepository eventRepo;
    private final GroupDivisionRepository groupRepo;
    private final TaskRepository taskRepo;
    private final TeamMemberRepository memberRepo;
    private final JobScopeRepository jobScopeRepo;
    private final UserRepository userRepo;
    private final AuthService auth;

    public SampleDataInitializer(EventRepository eventRepo, GroupDivisionRepository groupRepo,
                                 TaskRepository taskRepo, TeamMemberRepository memberRepo,
                                 JobScopeRepository jobScopeRepo, UserRepository userRepo,
                                 AuthService auth) {
        this.eventRepo = eventRepo;
        this.groupRepo = groupRepo;
        this.taskRepo = taskRepo;
        this.memberRepo = memberRepo;
        this.jobScopeRepo = jobScopeRepo;
        this.userRepo = userRepo;
        this.auth = auth;
    }

    @Override
    public void run(String... args) {
        if (eventRepo.count() > 0) {
            // Legacy databases: claim any events created before authentication existed.
            User legacyOwner = userRepo.findByEmailIgnoreCase("owner@eventflow.app")
                    .orElseGet(() -> userRepo.save(auth.register("owner@eventflow.app", "Aisya Rahman", "eventflow123")));
            eventRepo.findAll().stream()
                    .filter(e -> e.getOwner() == null)
                    .forEach(e -> { e.setOwner(legacyOwner); eventRepo.save(e); });
            return;
        }

        // Demo account that owns the sample events (owner@eventflow.app / eventflow123)
        User owner = userRepo.findByEmailIgnoreCase("owner@eventflow.app")
                .orElseGet(() -> userRepo.save(auth.register("owner@eventflow.app", "Aisya Rahman", "eventflow123")));

        // ---- Event 1: Annual University Gala 2027 ----
        Event gala = new Event(
                "Annual University Gala 2027",
                LocalDate.now().plusDays(45),
                "The flagship black-tie gala celebrating the university's 60th anniversary. 350 guests including alumni, faculty, and industry partners.");
        gala.setVenue("Grand Ballroom, Hotel Meridien");
        gala.setOwner(owner);
        eventRepo.save(gala);

        GroupDivision logistics = group(gala, "Logistics", "Venue, equipment, transportation and on-the-day coordination.");
        GroupDivision publicity = group(gala, "Publicity", "Promotion, media coverage, invitations and design.");
        GroupDivision catering = group(gala, "Catering", "Menu planning, vendors and dietary management.");

        TeamMember amir = member(logistics, "Amir Hakim", "Group Leader", "amir.hakim@gala.edu");
        TeamMember sara = member(logistics, "Sara Lim", "Coordinator", "sara.lim@gala.edu");
        TeamMember wei = member(logistics, "Wei Chen", "Member", "wei.chen@gala.edu");

        TeamMember nadia = member(publicity, "Nadia Rahman", "Group Leader", "nadia.r@gala.edu");
        TeamMember farid = member(publicity, "Farid Aziz", "Designer", "farid.aziz@gala.edu");

        TeamMember kim = member(catering, "Kim Suriati", "Group Leader", "kim.s@gala.edu");
        TeamMember josh = member(catering, "Josh Tan", "Member", "josh.tan@gala.edu");

        groupRepo.saveAll(List.of(logistics, publicity, catering));
        memberRepo.saveAll(List.of(amir, sara, wei, nadia, farid, kim, josh));
        logistics.setLeader(amir);
        publicity.setLeader(nadia);
        catering.setLeader(kim);
        groupRepo.saveAll(List.of(logistics, publicity, catering));

        task(logistics, "Confirm ballroom layout & stage dimensions", "Scale floor plan to fit 35 round tables", amir, Task.Priority.HIGH, Task.Status.IN_PROGRESS, LocalDateTime.now().plusHours(10));
        task(logistics, "Rent LED wall and lighting rig", "Quotes from 3 vendors collected", wei, Task.Priority.MEDIUM, Task.Status.TODO, LocalDateTime.now().plusDays(9));
        task(logistics, "Arrange guest shuttle service", "Two 40-seater coaches from main campus", sara, Task.Priority.LOW, Task.Status.TODO, LocalDateTime.now().plusDays(20));
        task(logistics, "Book backup generator", "Vendor confirmed; awaiting signed SLA", amir, Task.Priority.HIGH, Task.Status.TODO, LocalDateTime.now().minusHours(6));
        task(logistics, "Print directional signage", "Bilingual signage, 24 pieces", sara, Task.Priority.LOW, Task.Status.DONE, LocalDateTime.now().minusDays(2));

        task(publicity, "Launch Instagram teaser campaign", "Three posts per week until event week", nadia, Task.Priority.HIGH, Task.Status.IN_PROGRESS, LocalDateTime.now().plusDays(1));
        task(publicity, "Design official gala invitation suite", "Print + digital e-card versions", farid, Task.Priority.HIGH, Task.Status.TODO, LocalDateTime.now().plusDays(4));
        task(publicity, "Invite media partners", "Campus radio and alumni magazine", nadia, Task.Priority.MEDIUM, Task.Status.TODO, LocalDateTime.now().plusDays(12));
        task(publicity, "Commission event photography team", "Two photographers + same-night editing", farid, Task.Priority.MEDIUM, Task.Status.DONE, LocalDateTime.now().minusDays(5));

        task(catering, "Finalize 5-course menu with hotel chef", "Include halal and vegetarian tracks", kim, Task.Priority.HIGH, Task.Status.IN_PROGRESS, LocalDateTime.now().plusDays(6));
        task(catering, "Collect guest dietary requirements", "Sync with registration portal", josh, Task.Priority.MEDIUM, Task.Status.TODO, LocalDateTime.now().plusDays(15));
        task(catering, "Coordinate dessert bar sponsorship", "Local patisserie interested", kim, Task.Priority.LOW, Task.Status.DONE, LocalDateTime.now().minusDays(8));

        scope(logistics, "Venue arrangements and reservations", amir, false);
        scope(logistics, "Stage setup and decorations", wei, false);
        scope(logistics, "Audio-visual equipment management", wei, true);
        scope(logistics, "Guest registration and seating", sara, false);
        scope(logistics, "Transportation and event-day coordination", amir, false);

        scope(publicity, "Social media promotion", nadia, true);
        scope(publicity, "Poster and banner design", farid, false);
        scope(publicity, "Guest invitations", nadia, false);
        scope(publicity, "Marketing campaigns", farid, false);
        scope(publicity, "Photography and media coverage", nadia, false);

        scope(catering, "Menu planning", kim, true);
        scope(catering, "Food and beverage arrangements", josh, false);
        scope(catering, "Dietary requirements management", josh, false);
        scope(catering, "Catering vendor coordination", kim, false);
        scope(catering, "Food serving schedules", josh, false);

        // ---- Event 2: Charity Fundraising Night ----
        Event charity = new Event(
                "Charity Fundraising Night",
                LocalDate.now().plusDays(90),
                "An evening of performances and auctions raising funds for the campus scholarship fund. Target: RM 100,000.");
        charity.setVenue("University Amphitheatre");
        charity.setOwner(owner);
        eventRepo.save(charity);

        GroupDivision cLogi = group(charity, "Logistics", "Amphitheatre setup, safety and logistics.");
        GroupDivision cPub = group(charity, "Publicity", "Awareness campaign and donor outreach.");
        GroupDivision cSpon = group(charity, "Sponsorship", "Corporate sponsors and auction items.");

        TeamMember hana = member(cLogi, "Hana Yusof", "Group Leader", "hana.y@charity.edu");
        TeamMember ravi = member(cPub, "Ravi Kumar", "Group Leader", "ravi.k@charity.edu");
        TeamMember elena = member(cSpon, "Elena Wong", "Group Leader", "elena.w@charity.edu");
        TeamMember zack = member(cSpon, "Zack Idris", "Member", "zack.i@charity.edu");

        groupRepo.saveAll(List.of(cLogi, cPub, cSpon));
        memberRepo.saveAll(List.of(hana, ravi, elena, zack));
        cLogi.setLeader(hana);
        cPub.setLeader(ravi);
        cSpon.setLeader(elena);
        groupRepo.saveAll(List.of(cLogi, cPub, cSpon));

        task(cLogi, "Amphitheatre safety audit", "Fire exits and crowd capacity review", hana, Task.Priority.HIGH, Task.Status.TODO, LocalDateTime.now().plusDays(25));
        task(cPub, "Launch donation microsite", "With live donation tracker", ravi, Task.Priority.MEDIUM, Task.Status.IN_PROGRESS, LocalDateTime.now().plusDays(14));
        task(cSpon, "Secure title sponsor", "Targeting regional bank", elena, Task.Priority.HIGH, Task.Status.TODO, LocalDateTime.now().plusDays(30));
        task(cSpon, "Curate auction item list", "Minimum 12 items", zack, Task.Priority.MEDIUM, Task.Status.TODO, LocalDateTime.now().plusDays(40));

        scope(cLogi, "Amphitheatre arrangements and reservations", hana, false);
        scope(cLogi, "Safety and crowd management", hana, false);
        scope(cPub, "Donor outreach campaigns", ravi, false);
        scope(cPub, "Media and press coverage", ravi, false);
        scope(cSpon, "Corporate sponsorship negotiations", elena, false);
        scope(cSpon, "Auction item curation", zack, false);
    }

    private GroupDivision group(Event e, String name, String desc) {
        GroupDivision g = new GroupDivision();
        g.setName(name);
        g.setDescription(desc);
        g.setEvent(e);
        return g;
    }

    private TeamMember member(GroupDivision g, String name, String role, String contact) {
        TeamMember m = new TeamMember(name, role);
        m.setContact(contact);
        m.setGroup(g);
        return m;
    }

    private void task(GroupDivision g, String title, String desc, TeamMember assignee,
                      Task.Priority priority, Task.Status status, LocalDateTime due) {
        Task t = new Task();
        t.setTitle(title);
        t.setDescription(desc);
        t.setAssignee(assignee);
        t.setPriority(priority);
        t.setStatus(status);
        t.setDueDateTime(due);
        t.setGroup(g);
        taskRepo.save(t);
    }

    private void scope(GroupDivision g, String desc, TeamMember assignee, boolean completed) {
        JobScope s = new JobScope(desc);
        s.setAssignee(assignee);
        s.setCompleted(completed);
        s.setGroup(g);
        jobScopeRepo.save(s);
    }
}

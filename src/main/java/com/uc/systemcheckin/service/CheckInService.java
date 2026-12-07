package com.uc.systemcheckin.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.uc.systemcheckin.model.Attendance;
import com.uc.systemcheckin.model.Event;
import com.uc.systemcheckin.model.Student;
import com.uc.systemcheckin.repository.AttendanceRepository;
import com.uc.systemcheckin.repository.EventRepository;
import com.uc.systemcheckin.repository.StudentRepository;
import com.uc.systemcheckin.service.QrPayloadParser.Parsed;
import com.uc.systemcheckin.service.Views.ScanResult;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Server side of QRScanner.jsx: decode payload -> find student -> record today's check-in or check-out.
 * Each student can check in once and check out once per day; check-out requires a check-in first.
 */
@Service
public class CheckInService {

    public static final String CHECK_IN = "Check-in";
    public static final String CHECK_OUT = "Check-out";

    /** Machine-readable result of a scan (ScanResult.outcome). */
    public static final String SAVED = "SAVED";
    public static final String ALREADY = "ALREADY";
    public static final String NOT_CHECKED_IN = "NOT_CHECKED_IN";
    public static final String NOT_FOUND = "NOT_FOUND";
    public static final String ERROR = "ERROR";

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final StudentRepository students;
    private final EventRepository events;
    private final AttendanceRepository attendance;
    private final ObjectMapper mapper;
    private final ZoneId zone;

    public CheckInService(StudentRepository students, EventRepository events, AttendanceRepository attendance,
                          ObjectMapper mapper, @Value("${app.timezone:Asia/Phnom_Penh}") String tz) {
        this.students = students;
        this.events = events;
        this.attendance = attendance;
        this.mapper = mapper;
        this.zone = ZoneId.of(tz);
    }

    /** Check a student in (kept for existing callers). */
    public ScanResult process(String rawText) {
        return process(rawText, CHECK_IN);
    }

    public ScanResult checkIn(String rawText) {
        return process(rawText, CHECK_IN);
    }

    public ScanResult checkOut(String rawText) {
        return process(rawText, CHECK_OUT);
    }

    /** @param action "check-out" (any case, "out" also accepted) for check-out; anything else means check-in. */
    public ScanResult process(String rawText, String action) {
        boolean out = isCheckOut(action);
        String actionLabel = out ? CHECK_OUT : CHECK_IN;
        String text = rawText == null ? "" : rawText.trim();

        // Known ids are only needed for the vCard token search, so load lazily.
        Parsed parsed = QrPayloadParser.parse(text, lazyKnownIds(text), mapper);
        String scannedId = parsed.studentId();

        Optional<Student> matched = scannedId.isEmpty() ? Optional.empty() : students.findByStudentId(scannedId);

        List<Event> evts = events.findAllByOrderByIdDesc();
        String eventName = evts.stream()
                .filter(e -> parsed.eventId() != null && String.valueOf(e.getId()).equals(parsed.eventId()))
                .findFirst()
                .or(() -> evts.stream().findFirst())
                .map(Event::getName)
                .orElse(!parsed.eventName().isEmpty() ? parsed.eventName() : "ពិធីប្រគល់សញ្ញាបត្រ");

        String time = TIME.format(Instant.now().atZone(zone));

        if (matched.isEmpty()) {
            return new ScanResult(false, text,
                    parsed.name().isEmpty() ? "និស្សិតមិនស្គាល់" : parsed.name(),
                    scannedId.isEmpty() ? "—" : scannedId,
                    "រកមិនឃើញក្នុងបញ្ជីនិស្សិត", eventName, time, false, "", actionLabel, NOT_FOUND);
        }

        Student s = matched.get();
        String[] r = out ? doCheckOut(s) : doCheckIn(s, eventName);   // {outcome, note}
        String outcome = r[0];
        boolean saved = SAVED.equals(outcome) || ALREADY.equals(outcome);

        String meta = String.join(" • ", nz(s.getDegree()), nz(s.getCollege()), nz(s.getMajor()));
        return new ScanResult(true, text, s.getName(), s.getStudentId(), meta, eventName, time,
                saved, r[1], actionLabel, outcome);
    }

    private String[] doCheckIn(Student s, String eventName) {
        try {
            LocalDate today = LocalDate.now(zone);
            if (attendance.existsByStudentIdAndAttendanceDate(s.getStudentId(), today)) {
                return new String[]{ALREADY, "ថ្ងៃនេះបានកត់ត្រាចូលរួចហើយ"};
            }
            Attendance a = new Attendance();
            a.setStudentId(s.getStudentId());
            a.setAttendanceDate(today);
            a.setCheckIn(Instant.now());
            a.setStatus(Attendance.PRESENT);
            a.setEventName(eventName);
            a.setStudentName(s.getName());
            attendance.save(a);
            return new String[]{SAVED, "បានរក្សាទុកក្នុងវត្តមាន"};
        } catch (DataIntegrityViolationException dup) {
            // two scans raced; the unique (student, date) constraint kept only one row
            return new String[]{ALREADY, "ថ្ងៃនេះបានកត់ត្រាចូលរួចហើយ"};
        } catch (RuntimeException ex) {
            return new String[]{ERROR, ex.getMessage() == null ? "រក្សាទុកការកត់ត្រាចូលបរាជ័យ" : ex.getMessage()};
        }
    }

    private String[] doCheckOut(Student s) {
        try {
            LocalDate today = LocalDate.now(zone);
            Optional<Attendance> row = attendance.findByStudentIdAndAttendanceDate(s.getStudentId(), today);
            if (row.isEmpty()) {
                return new String[]{NOT_CHECKED_IN, "ថ្ងៃនេះមិនទាន់កត់ត្រាចូលទេ — សូមកត់ត្រាចូលជាមុនសិន"};
            }
            Attendance a = row.get();
            if (a.getCheckOut() != null) {
                return new String[]{ALREADY, "ថ្ងៃនេះបានកត់ត្រាចេញរួចហើយ"};
            }
            a.setCheckOut(Instant.now());
            attendance.save(a);
            return new String[]{SAVED, "បានរក្សាទុកការកត់ត្រាចេញក្នុងវត្តមាន"};
        } catch (RuntimeException ex) {
            return new String[]{ERROR, ex.getMessage() == null ? "រក្សាទុកការកត់ត្រាចេញបរាជ័យ" : ex.getMessage()};
        }
    }

    private static boolean isCheckOut(String action) {
        if (action == null) return false;
        String a = action.trim().toLowerCase().replace("_", "-");
        return a.equals("check-out") || a.equals("checkout") || a.equals("out");
    }

    private Set<String> lazyKnownIds(String text) {
        if (!text.toUpperCase().contains("BEGIN:VCARD")) return Set.of();
        Set<String> ids = new HashSet<>();
        students.findAll().forEach(s -> {
            if (s.getStudentId() != null) ids.add(s.getStudentId().trim());
        });
        return ids;
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}

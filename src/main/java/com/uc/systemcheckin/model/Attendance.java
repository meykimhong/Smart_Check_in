package com.uc.systemcheckin.model;

import jakarta.persistence.*;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "attendance", uniqueConstraints = {
        @UniqueConstraint(name = "uq_attendance_student_date", columnNames = {"student_id", "attendance_date"})
})
public class Attendance {

    public static final String PRESENT = "Present";
    public static final String LATE = "Late";
    public static final String ABSENT = "Absent";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "student_id", nullable = false)
    private String studentId;

    @Column(name = "attendance_date")
    private LocalDate attendanceDate;

    @Column(name = "check_in")
    private Instant checkIn;

    /** Set when the student is scanned for check-out; null until then. */
    @Column(name = "check_out")
    private Instant checkOut;

    private String status = PRESENT;

    /** Name of the event the student checked in to (nullable for older rows). */
    @Column(name = "student_name")
    private String studentName;

    @Column(name = "event_name")
    private String eventName;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getStudentId() { return studentId; }
    public void setStudentId(String studentId) { this.studentId = studentId; }
    public LocalDate getAttendanceDate() { return attendanceDate; }
    public void setAttendanceDate(LocalDate attendanceDate) { this.attendanceDate = attendanceDate; }
    public Instant getCheckIn() { return checkIn; }
    public void setCheckIn(Instant checkIn) { this.checkIn = checkIn; }
    public Instant getCheckOut() { return checkOut; }
    public void setCheckOut(Instant checkOut) { this.checkOut = checkOut; }
    public String getStudentName() { return studentName; }
    public void setStudentName(String studentName) { this.studentName = studentName; }
    public String getEventName() { return eventName; }
    public void setEventName(String eventName) { this.eventName = eventName; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}


package com.attendance.entity;

import jakarta.persistence.*;
import java.time.Duration;
import java.time.LocalDateTime;

@Entity
@Table(name = "attendance_sessions", indexes = {
		@Index(name = "idx_employee_checkin", columnList = "employee_id, check_in"),
		@Index(name = "idx_open_sessions", columnList = "check_out") })
public class AttendanceSession {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = true)
	@JoinColumn(name = "employee_id", nullable = true)
	private Employee employee;

    // Immutable employee identity snapshot retained if the login account is permanently deleted.
    @Column(name = "employee_id_snapshot")
    private String employeeIdSnapshot;

    @Column(name = "employee_name_snapshot")
    private String employeeNameSnapshot;

    @Column(name = "employee_department_snapshot")
    private String employeeDepartmentSnapshot;

    @Column(name = "check_in_selfie_path", length = 255)
    private String checkInSelfiePath;

    @Column(name = "check_out_selfie_path", length = 255)
    private String checkOutSelfiePath;

    public String getCheckInSelfiePath() { return checkInSelfiePath; }
    public void setCheckInSelfiePath(String value) { this.checkInSelfiePath = value; }
    public String getCheckOutSelfiePath() { return checkOutSelfiePath; }
    public void setCheckOutSelfiePath(String value) { this.checkOutSelfiePath = value; }

    public String getEmployeeIdSnapshot() { return employeeIdSnapshot; }
    public void setEmployeeIdSnapshot(String value) { this.employeeIdSnapshot = value; }
    public String getEmployeeNameSnapshot() { return employeeNameSnapshot; }
    public void setEmployeeNameSnapshot(String value) { this.employeeNameSnapshot = value; }
    public String getEmployeeDepartmentSnapshot() { return employeeDepartmentSnapshot; }
    public void setEmployeeDepartmentSnapshot(String value) { this.employeeDepartmentSnapshot = value; }

	@Column(name = "check_in", nullable = false)
	private LocalDateTime checkIn;

	@Column(name = "check_out")
	private LocalDateTime checkOut;

	// MANUAL or AUTOMATIC
	@Column(nullable = false)
	private String checkOutType = "MANUAL";

	
    // Device/network metadata captured at each attendance action.
    @Column(name = "check_in_ip", length = 80)
    private String checkInIp;
    @Column(name = "check_in_user_agent", length = 500)
    private String checkInUserAgent;
    @Column(name = "check_in_device", length = 120)
    private String checkInDevice;
    @Column(name = "check_in_os", length = 120)
    private String checkInOs;
    @Column(name = "check_in_browser", length = 120)
    private String checkInBrowser;
    @Column(name = "check_in_latitude")
    private Double checkInLatitude;
    @Column(name = "check_in_longitude")
    private Double checkInLongitude;
    @Column(name = "check_in_accuracy")
    private Double checkInAccuracy;

    @Column(name = "check_out_ip", length = 80)
    private String checkOutIp;
    @Column(name = "check_out_user_agent", length = 500)
    private String checkOutUserAgent;
    @Column(name = "check_out_device", length = 120)
    private String checkOutDevice;
    @Column(name = "check_out_os", length = 120)
    private String checkOutOs;
    @Column(name = "check_out_browser", length = 120)
    private String checkOutBrowser;
    @Column(name = "check_out_latitude")
    private Double checkOutLatitude;
    @Column(name = "check_out_longitude")
    private Double checkOutLongitude;
    @Column(name = "check_out_accuracy")
    private Double checkOutAccuracy;

    public String getCheckInIp(){return checkInIp;} public void setCheckInIp(String v){checkInIp=v;}
    public String getCheckInUserAgent(){return checkInUserAgent;} public void setCheckInUserAgent(String v){checkInUserAgent=v;}
    public String getCheckInDevice(){return checkInDevice;} public void setCheckInDevice(String v){checkInDevice=v;}
    public String getCheckInOs(){return checkInOs;} public void setCheckInOs(String v){checkInOs=v;}
    public String getCheckInBrowser(){return checkInBrowser;} public void setCheckInBrowser(String v){checkInBrowser=v;}
    public Double getCheckInLatitude(){return checkInLatitude;} public void setCheckInLatitude(Double v){checkInLatitude=v;}
    public Double getCheckInLongitude(){return checkInLongitude;} public void setCheckInLongitude(Double v){checkInLongitude=v;}
    public Double getCheckInAccuracy(){return checkInAccuracy;} public void setCheckInAccuracy(Double v){checkInAccuracy=v;}
    public String getCheckOutIp(){return checkOutIp;} public void setCheckOutIp(String v){checkOutIp=v;}
    public String getCheckOutUserAgent(){return checkOutUserAgent;} public void setCheckOutUserAgent(String v){checkOutUserAgent=v;}
    public String getCheckOutDevice(){return checkOutDevice;} public void setCheckOutDevice(String v){checkOutDevice=v;}
    public String getCheckOutOs(){return checkOutOs;} public void setCheckOutOs(String v){checkOutOs=v;}
    public String getCheckOutBrowser(){return checkOutBrowser;} public void setCheckOutBrowser(String v){checkOutBrowser=v;}
    public Double getCheckOutLatitude(){return checkOutLatitude;} public void setCheckOutLatitude(Double v){checkOutLatitude=v;}
    public Double getCheckOutLongitude(){return checkOutLongitude;} public void setCheckOutLongitude(Double v){checkOutLongitude=v;}
    public Double getCheckOutAccuracy(){return checkOutAccuracy;} public void setCheckOutAccuracy(Double v){checkOutAccuracy=v;}

	public AttendanceSession() {
	}

	public Long getId() {
		return id;
	}

	public void setId(Long id) {
		this.id = id;
	}

	public Employee getEmployee() {
		return employee;
	}

	public void setEmployee(Employee employee) {
		this.employee = employee;
	}

	public LocalDateTime getCheckIn() {
		return checkIn;
	}

	public void setCheckIn(LocalDateTime checkIn) {
		this.checkIn = checkIn;
	}

	public LocalDateTime getCheckOut() {
		return checkOut;
	}

	public void setCheckOut(LocalDateTime checkOut) {
		this.checkOut = checkOut;
	}

	public String getCheckOutType() {
		return checkOutType;
	}

	public void setCheckOutType(String checkOutType) {
		this.checkOutType = checkOutType;
	}

	public long getDurationMinutes() {
		if (checkIn == null || checkOut == null) {
			return 0;
		}

		return Duration.between(checkIn, checkOut).toMinutes();
	}

	public boolean isCurrentlyWorking() {
		return checkIn != null && checkOut == null;
	}
}

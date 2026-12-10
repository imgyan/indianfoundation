package com.attendance.entity;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "employees", uniqueConstraints = {
		@UniqueConstraint(name = "uk_employee_id", columnNames = "employee_id"),
		@UniqueConstraint(name = "uk_employee_username", columnNames = "username") })
public class Employee {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "employee_id", nullable = false, unique = true)
	private String employeeId;

	@Column(nullable = false, unique = true)
	private String username;

	@Column(nullable = false)
	private String password;

	@Column(nullable = false)
	private String name;

	private String email;

	private String phone;

	private String department;

	private String designation;

	@Column(name = "profile_photo_file_name", length = 100)
	private String profilePhotoFileName;

	private LocalDateTime joiningDate;


	// Inclusive final date of employment; null means currently employed.

	@Column(name = "last_working_date")

	private LocalDate lastWorkingDate;
	// ADMIN or EMPLOYEE
	@Column(nullable = false)
	private String role = "EMPLOYEE";

	@Column(nullable = false)
	private boolean active = true;

	@Column(nullable = false)
	private LocalDateTime createdAt;

	@PrePersist
	public void beforeSave() {
		if (createdAt == null) {
			createdAt = LocalDateTime.now();
		}
	}

	public Employee() {
	}

	public Long getId() {
		return id;
	}

	public void setId(Long id) {
		this.id = id;
	}

	public String getEmployeeId() {
		return employeeId;
	}

	public void setEmployeeId(String employeeId) {
		this.employeeId = employeeId;
	}

	public String getUsername() {
		return username;
	}

	public void setUsername(String username) {
		this.username = username;
	}

	public String getPassword() {
		return password;
	}

	public void setPassword(String password) {
		this.password = password;
	}

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public String getEmail() {
		return email;
	}

	public void setEmail(String email) {
		this.email = email;
	}

	public String getPhone() {
		return phone;
	}

	public void setPhone(String phone) {
		this.phone = phone;
	}

	public String getDepartment() {
		return department;
	}

	public void setDepartment(String department) {
		this.department = department;
	}

	public String getDesignation() {
		return designation;
	}

	public void setDesignation(String designation) {
		this.designation = designation;
	}

	public String getProfilePhotoFileName() {
		return profilePhotoFileName;
	}

	public void setProfilePhotoFileName(String profilePhotoFileName) {
		this.profilePhotoFileName = profilePhotoFileName;
	}

	public LocalDateTime getJoiningDate() {
		return joiningDate;
	}

	public void setJoiningDate(LocalDateTime joiningDate) {
		this.joiningDate = joiningDate;
	}

	public LocalDate getLastWorkingDate() {

	    return lastWorkingDate;

	}


	public void setLastWorkingDate(LocalDate lastWorkingDate) {

	    this.lastWorkingDate = lastWorkingDate;

	}


	public String getRole() {
		return role;
	}

	public void setRole(String role) {
		this.role = role;
	}

	public boolean isActive() {
		return active;
	}

	public void setActive(boolean active) {
		this.active = active;
	}

	public LocalDateTime getCreatedAt() {
		return createdAt;
	}

	public void setCreatedAt(LocalDateTime createdAt) {
		this.createdAt = createdAt;
	}
}

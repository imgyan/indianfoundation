package com.attendance.security;

import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import com.attendance.entity.Employee;
import com.attendance.repository.EmployeeRepository;

@Service
public class CustomUserDetailsService implements UserDetailsService {

	private final EmployeeRepository employeeRepository;

	public CustomUserDetailsService(EmployeeRepository employeeRepository) {
		this.employeeRepository = employeeRepository;
	}

	@Override
	public UserDetails loadUserByUsername(String loginId) throws UsernameNotFoundException {

		Employee employee = employeeRepository.findByEmployeeId(loginId)
				.or(() -> employeeRepository.findByUsername(loginId))
				.orElseThrow(() -> new UsernameNotFoundException("User not found"));

		if (!employee.isActive()) {
			throw new UsernameNotFoundException("Account is inactive");
		}

		return User.builder().username(employee.getEmployeeId()).password(employee.getPassword())
				.roles(employee.getRole()).disabled(!employee.isActive()).build();
	}
}

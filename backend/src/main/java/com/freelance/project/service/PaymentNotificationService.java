package com.freelance.project.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.freelance.project.client.CompanyServiceClient;
import com.freelance.project.client.EmployeeServiceClient;
import com.freelance.project.client.FinanceServiceClient;
import com.freelance.project.dto.CompanyDto;
import com.freelance.project.dto.EmployeeDto;
import com.freelance.project.dto.PaymentNotificationDto;
import com.freelance.project.entity.Project;
import com.freelance.project.entity.ProjectEmployee;
import com.freelance.project.entity.ProjectEmployeeStatus;
import com.freelance.project.repository.ProjectEmployeeRepository;
import com.freelance.project.repository.ProjectRepository;

@Service
public class PaymentNotificationService {
    
    private static final Logger logger = LoggerFactory.getLogger(PaymentNotificationService.class);
    
    @Autowired
    private ProjectRepository projectRepository;
    
    @Autowired
    private ProjectEmployeeRepository projectEmployeeRepository;
    
    @Autowired
    private EmployeeServiceClient employeeServiceClient;
    
    @Autowired
    private CompanyServiceClient companyServiceClient;
    
    @Autowired
    private FinanceServiceClient financeServiceClient;
    
    /**
     * Prepare payment data for a completed project
     */
    public PaymentNotificationDto preparePaymentData(Long projectId) {
        logger.info("Preparing payment data for project: {}", projectId);
        
        // Get project details
        Project project = projectRepository.findById(projectId)
            .orElseThrow(() -> new RuntimeException("Project not found: " + projectId));
        
        // Get client company details
        CompanyDto clientCompany = companyServiceClient.getCompanyById(project.getClientCompanyId());
        
        // Get vendor company details with bank information
        CompanyDto vendorCompany = companyServiceClient.getCompanyBankDetails(project.getVendorCompanyId());
        
        // Get working employees and their payment details
        List<ProjectEmployee> workingEmployees = projectEmployeeRepository
            .findByProjectProjectIdAndStatus(projectId, ProjectEmployeeStatus.WORKING);
        
        List<PaymentNotificationDto.EmployeePaymentDto> employeePayments = new ArrayList<>();
        int totalWorkingDays = 0;
        BigDecimal totalEstimatedCost = BigDecimal.ZERO;
        
        for (ProjectEmployee projectEmployee : workingEmployees) {
            try {
                // Get employee details including daily rate
                EmployeeDto employee = employeeServiceClient.getEmployeeById(projectEmployee.getEmployeeId());
                
                // Create employee payment data
                PaymentNotificationDto.EmployeePaymentDto employeePayment = 
                    new PaymentNotificationDto.EmployeePaymentDto();
                
                employeePayment.setEmployeeId(employee.getEmployeeId());
                employeePayment.setEmployeeName(employee.getFullName());
                employeePayment.setEmployeeEmail(employee.getEmail());
                employeePayment.setDailyRate(employee.getDailyRate());
                employeePayment.setWorkingDays(projectEmployee.getWorkingDays());
                employeePayment.setWorkedStartDate(projectEmployee.getWorkedStartDate());
                employeePayment.setWorkedEndDate(projectEmployee.getWorkedEndDate());
                
                // Calculate estimated payment (raw data for finance team)
                if (employee.getDailyRate() != null && projectEmployee.getWorkingDays() != null) {
                    BigDecimal estimatedPayment = BigDecimal.valueOf(employee.getDailyRate())
                        .multiply(BigDecimal.valueOf(projectEmployee.getWorkingDays()));
                    employeePayment.setEstimatedPayment(estimatedPayment);
                    totalEstimatedCost = totalEstimatedCost.add(estimatedPayment);
                }
                
                employeePayments.add(employeePayment);
                totalWorkingDays += projectEmployee.getWorkingDays() != null ? projectEmployee.getWorkingDays() : 0;
                
            } catch (Exception e) {
                logger.error("Failed to get payment data for employee {}: {}", 
                    projectEmployee.getEmployeeId(), e.getMessage());
                // Continue with other employees
            }
        }
        
        // Create payment notification DTO
        PaymentNotificationDto paymentData = new PaymentNotificationDto();
        
        // Project information
        paymentData.setProjectId(project.getProjectId());
        paymentData.setProjectTitle(project.getProjectTitle());
        paymentData.setProjectBudget(project.getProjectBudget());
        paymentData.setProjectStartDate(project.getProjectStartDate());
        paymentData.setProjectEndDate(project.getProjectEndDate());
        paymentData.setCompletionDate(LocalDateTime.now());
        
        // Client company information
        paymentData.setClientCompanyId(clientCompany.getCompanyId());
        paymentData.setClientCompanyName(clientCompany.getCompanyName());
        paymentData.setClientCompanyEmail(clientCompany.getCompanyEmail());
        
        // Vendor company information and bank details
        paymentData.setVendorCompanyId(vendorCompany.getCompanyId());
        paymentData.setVendorCompanyName(vendorCompany.getCompanyName());
        paymentData.setVendorCompanyEmail(vendorCompany.getCompanyEmail());
        paymentData.setBankName(vendorCompany.getBankName());
        paymentData.setBankAccountNumber(vendorCompany.getBankAccountNumber());
        paymentData.setBankRoutingNumber(vendorCompany.getBankRoutingNumber());
        paymentData.setBankSwiftCode(vendorCompany.getBankSwiftCode());
        
        // Employee payment details
        paymentData.setEmployeePayments(employeePayments);
        paymentData.setTotalWorkingDays(totalWorkingDays);
        paymentData.setTotalEstimatedCost(totalEstimatedCost);
        
        logger.info("Payment data prepared for project {} with {} employees, total estimated cost: {}", 
            projectId, employeePayments.size(), totalEstimatedCost);
        
        return paymentData;
    }
    
    /**
     * Send payment notification to finance team
     */
    public boolean sendToFinanceTeam(Long projectId) {
        logger.info("Sending payment notification to finance team for project: {}", projectId);
        
        try {
            PaymentNotificationDto paymentData = preparePaymentData(projectId);
            boolean success = financeServiceClient.sendPaymentNotification(paymentData);
            
            if (success) {
                logger.info("Payment notification sent successfully for project: {}", projectId);
            } else {
                logger.error("Failed to send payment notification for project: {}", projectId);
            }
            
            return success;
            
        } catch (Exception e) {
            logger.error("Error sending payment notification for project {}: {}", projectId, e.getMessage());
            throw new RuntimeException("Failed to send payment notification: " + e.getMessage(), e);
        }
    }
    
    /**
     * Send bulk payment notifications for multiple projects
     */
    public boolean sendBulkPaymentNotifications(List<Long> projectIds) {
        logger.info("Sending bulk payment notifications for {} projects", projectIds.size());
        
        try {
            List<PaymentNotificationDto> paymentDataList = new ArrayList<>();
            
            for (Long projectId : projectIds) {
                try {
                    PaymentNotificationDto paymentData = preparePaymentData(projectId);
                    paymentDataList.add(paymentData);
                } catch (Exception e) {
                    logger.error("Failed to prepare payment data for project {}: {}", projectId, e.getMessage());
                    // Continue with other projects
                }
            }
            
            if (paymentDataList.isEmpty()) {
                logger.warn("No valid payment data to send");
                return false;
            }
            
            boolean success = financeServiceClient.sendBulkPaymentNotifications(paymentDataList);
            
            if (success) {
                logger.info("Bulk payment notifications sent successfully for {} projects", paymentDataList.size());
            } else {
                logger.error("Failed to send bulk payment notifications");
            }
            
            return success;
            
        } catch (Exception e) {
            logger.error("Error sending bulk payment notifications: {}", e.getMessage());
            throw new RuntimeException("Failed to send bulk payment notifications: " + e.getMessage(), e);
        }
    }
    
    /**
     * Check if finance service is available
     */
    public boolean isFinanceServiceAvailable() {
        return financeServiceClient.isFinanceServiceAvailable();
    }
    
    /**
     * Get payment data without sending (for preview/validation)
     */
    public PaymentNotificationDto getPaymentDataPreview(Long projectId) {
        logger.debug("Getting payment data preview for project: {}", projectId);
        
        return preparePaymentData(projectId);
    }
}
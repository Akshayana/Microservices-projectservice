package com.freelance.project.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.freelance.project.client.EmployeeServiceClient;
import com.freelance.project.dto.EmployeeDto;
import com.freelance.project.entity.Project;

@Service
public class CompanyValidationService {
    
    private static final Logger logger = LoggerFactory.getLogger(CompanyValidationService.class);
    
    @Autowired
    private EmployeeServiceClient employeeServiceClient;
    
    /**
     * Validate that employee belongs to the project's vendor company
     */
    public boolean validateEmployeeCompanyMatch(Long employeeId, Project project) {
        logger.debug("Validating employee {} company match with project {}", employeeId, project.getProjectId());
        
        try {
            EmployeeDto employee = employeeServiceClient.getEmployeeById(employeeId);
            Long employeeCompanyId = employee.getCompanyId();
            Long projectVendorCompanyId = project.getVendorCompanyId();
            
            boolean isMatch = employeeCompanyId.equals(projectVendorCompanyId);
            
            if (!isMatch) {
                logger.warn("Company mismatch: Employee {} belongs to company {} but project {} requires vendor company {}", 
                    employeeId, employeeCompanyId, project.getProjectId(), projectVendorCompanyId);
            }
            
            return isMatch;
            
        } catch (Exception e) {
            logger.error("Error validating employee company match: {}", e.getMessage());
            return false;
        }
    }
    
    /**
     * Validate that client and vendor companies are different
     */
    public boolean validateDifferentCompanies(Long clientCompanyId, Long vendorCompanyId) {
        boolean isDifferent = !clientCompanyId.equals(vendorCompanyId);
        
        if (!isDifferent) {
            logger.warn("Client and vendor company cannot be the same: {}", clientCompanyId);
        }
        
        return isDifferent;
    }
}
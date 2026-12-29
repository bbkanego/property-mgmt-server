package com.propertymanagement.server.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * A rental application: a prospect asking to lease one unit. ERD: Unit →
 * Application is one-to-many — a unit can attract several applications over
 * time, and the same prospect can apply to different units.
 *
 * The applicant is captured as contact details rather than a Tenant row:
 * they are not a tenant until approved, at which point the service layer
 * creates the Tenant and the Lease (see Tenant, Lease).
 *
 * status moves SUBMITTED → SCREENING → APPROVED | REJECTED | WITHDRAWN;
 * createdAt (inherited) is the audit trail for when each step happened.
 */
@Entity
@Table(name = "applications")
public class Application extends BaseEntity {

    @ManyToOne(optional = false)
    @JoinColumn(name = "unit_id", nullable = false)
    private Unit unit;

    /**
     * The account that filed this application — set when an APPLICANT-role
     * user submits through the API. NULL for filings made on behalf of a
     * prospect who has no account.
     */
    @ManyToOne
    @JoinColumn(name = "applicant_user_id")
    private User applicantUser;

    @Column(name = "applicant_name", nullable = false, length = 125)
    private String applicantName;

    /** Nullable until contact details are collected during screening. */
    @Column(name = "applicant_email", length = 255)
    private String applicantEmail;

    @Column(name = "applicant_phone", length = 32)
    private String applicantPhone;

    /** Date the applicant hopes to move in; NULL when not stated at filing. */
    @Column(name = "desired_move_in_date")
    private LocalDate desiredMoveInDate;

    /** Household composition; each NULL when not collected. */
    @Column(name = "household_adults")
    private Integer householdAdults;

    @Column(name = "household_children")
    private Integer householdChildren;

    @Column(name = "household_pets")
    private Integer householdPets;

    /** Employment details; NULL when not collected. */
    @Column(name = "employer", length = 125)
    private String employer;

    /** Applicant annual income in USD; NULL when not collected. */
    @Column(name = "annual_income", precision = 12, scale = 2)
    private BigDecimal annualIncome;

    /** Emergency contact, collected at filing; all NULL when skipped. */
    @Column(name = "emergency_contact_name", length = 125)
    private String emergencyContactName;

    @Column(name = "emergency_contact_relationship", length = 64)
    private String emergencyContactRelationship;

    @Column(name = "emergency_contact_phone", length = 32)
    private String emergencyContactPhone;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private ApplicationStatus status;

    protected Application() {
        // JPA.
    }

    public Application(Unit unit, String applicantName) {
        this(unit, applicantName, ApplicationStatus.SUBMITTED);
    }

    public Application(Unit unit, String applicantName, ApplicationStatus status) {
        if (unit == null || applicantName == null || status == null) {
            throw new IllegalArgumentException("unit, applicantName and status are required");
        }
        this.unit = unit;
        this.applicantName = applicantName;
        this.status = status;
    }

    public Unit getUnit() {
        return unit;
    }

    public User getApplicantUser() {
        return applicantUser;
    }

    public void setApplicantUser(User applicantUser) {
        this.applicantUser = applicantUser;
    }

    public String getApplicantName() {
        return applicantName;
    }

    public void setApplicantName(String applicantName) {
        this.applicantName = applicantName;
    }

    public String getApplicantEmail() {
        return applicantEmail;
    }

    public void setApplicantEmail(String applicantEmail) {
        this.applicantEmail = applicantEmail;
    }

    public String getApplicantPhone() {
        return applicantPhone;
    }

    public void setApplicantPhone(String applicantPhone) {
        this.applicantPhone = applicantPhone;
    }

    public LocalDate getDesiredMoveInDate() {
        return desiredMoveInDate;
    }

    public void setDesiredMoveInDate(LocalDate desiredMoveInDate) {
        this.desiredMoveInDate = desiredMoveInDate;
    }

    public Integer getHouseholdAdults() {
        return householdAdults;
    }

    public void setHouseholdAdults(Integer householdAdults) {
        this.householdAdults = householdAdults;
    }

    public Integer getHouseholdChildren() {
        return householdChildren;
    }

    public void setHouseholdChildren(Integer householdChildren) {
        this.householdChildren = householdChildren;
    }

    public Integer getHouseholdPets() {
        return householdPets;
    }

    public void setHouseholdPets(Integer householdPets) {
        this.householdPets = householdPets;
    }

    public String getEmployer() {
        return employer;
    }

    public void setEmployer(String employer) {
        this.employer = employer;
    }

    public BigDecimal getAnnualIncome() {
        return annualIncome;
    }

    public void setAnnualIncome(BigDecimal annualIncome) {
        this.annualIncome = annualIncome;
    }

    public String getEmergencyContactName() {
        return emergencyContactName;
    }

    public void setEmergencyContactName(String emergencyContactName) {
        this.emergencyContactName = emergencyContactName;
    }

    public String getEmergencyContactRelationship() {
        return emergencyContactRelationship;
    }

    public void setEmergencyContactRelationship(String emergencyContactRelationship) {
        this.emergencyContactRelationship = emergencyContactRelationship;
    }

    public String getEmergencyContactPhone() {
        return emergencyContactPhone;
    }

    public void setEmergencyContactPhone(String emergencyContactPhone) {
        this.emergencyContactPhone = emergencyContactPhone;
    }

    public ApplicationStatus getStatus() {
        return status;
    }

    public void setStatus(ApplicationStatus status) {
        this.status = status;
    }

    @Override
    public String toString() {
        return "Application{id=" + getId() + ", unitId=" + (unit == null ? null : unit.getId())
                + ", applicant='" + applicantName + "', status=" + status + "}";
    }
}

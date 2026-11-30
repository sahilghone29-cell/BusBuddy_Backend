package com.busbuddy.entity;

import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "buses")
public class Bus {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "bus_code", nullable = false, unique = true, length = 30)
    private String busCode;

    @Column(name = "registration_number", nullable = false, unique = true, length = 30)
    private String registrationNumber;

    @Column(name = "operator_name", nullable = false, length = 120)
    private String operatorName;

    @Column(name = "bus_name", nullable = false, length = 120)
    private String busName;

    @Column(name = "bus_type", nullable = false, length = 40)
    private String busType;

    @Column(name = "ac_type", nullable = false, length = 15)
    private String acType;

    @Column(name = "seat_layout_type", nullable = false, length = 25)
    private String seatLayoutType;

    @Column(name = "seating_capacity", nullable = false)
    private Integer seatingCapacity;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String amenities = "";

    @Column(name = "operational_status", nullable = false, length = 20)
    private String operationalStatus = "ACTIVE";

    @Column(name = "is_demo", nullable = false)
    private boolean isDemo = false;

    @Column(name = "data_source", nullable = false, length = 40)
    private String dataSource = "DEMO";

    @Column(name = "operator_category", nullable = false, length = 30)
    private String operatorCategory = "DEMO";

    @Column(name = "state_name", length = 100)
    private String stateName;

    @Column(name = "source_attribution", length = 255)
    private String sourceAttribution;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt = OffsetDateTime.now();

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt = OffsetDateTime.now();

    @PreUpdate
    public void onUpdate() { this.updatedAt = OffsetDateTime.now(); }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public String getBusCode() { return busCode; }
    public void setBusCode(String busCode) { this.busCode = busCode; }
    public String getRegistrationNumber() { return registrationNumber; }
    public void setRegistrationNumber(String registrationNumber) { this.registrationNumber = registrationNumber; }
    public String getOperatorName() { return operatorName; }
    public void setOperatorName(String operatorName) { this.operatorName = operatorName; }
    public String getBusName() { return busName; }
    public void setBusName(String busName) { this.busName = busName; }
    public String getBusType() { return busType; }
    public void setBusType(String busType) { this.busType = busType; }
    public String getAcType() { return acType; }
    public void setAcType(String acType) { this.acType = acType; }
    public String getSeatLayoutType() { return seatLayoutType; }
    public void setSeatLayoutType(String seatLayoutType) { this.seatLayoutType = seatLayoutType; }
    public Integer getSeatingCapacity() { return seatingCapacity; }
    public void setSeatingCapacity(Integer seatingCapacity) { this.seatingCapacity = seatingCapacity; }
    public String getAmenities() { return amenities; }
    public void setAmenities(String amenities) { this.amenities = amenities; }
    public String getOperationalStatus() { return operationalStatus; }
    public void setOperationalStatus(String operationalStatus) { this.operationalStatus = operationalStatus; }
    public boolean isDemo() { return isDemo; }
    public void setDemo(boolean demo) { isDemo = demo; }
    public String getDataSource() { return dataSource; }
    public void setDataSource(String dataSource) { this.dataSource = dataSource; }
    public String getOperatorCategory() { return operatorCategory; }
    public void setOperatorCategory(String operatorCategory) { this.operatorCategory = operatorCategory; }
    public String getStateName() { return stateName; }
    public void setStateName(String stateName) { this.stateName = stateName; }
    public String getSourceAttribution() { return sourceAttribution; }
    public void setSourceAttribution(String sourceAttribution) { this.sourceAttribution = sourceAttribution; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(OffsetDateTime createdAt) { this.createdAt = createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(OffsetDateTime updatedAt) { this.updatedAt = updatedAt; }
}

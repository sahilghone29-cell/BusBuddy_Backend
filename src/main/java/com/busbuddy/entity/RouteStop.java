package com.busbuddy.entity;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "route_stops")
public class RouteStop {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "route_id", nullable = false)
    private Route route;

    @Column(name = "stop_order", nullable = false)
    private Integer stopOrder;

    @Column(name = "stop_name", nullable = false, length = 120)
    private String stopName;

    @Column(name = "city_name", nullable = false, length = 80)
    private String cityName;

    @Column(nullable = false)
    private Double latitude;

    @Column(nullable = false)
    private Double longitude;

    @Column(name = "arrival_offset_minutes", nullable = false)
    private Integer arrivalOffsetMinutes = 0;

    @Column(name = "is_boarding_point", nullable = false)
    private boolean isBoardingPoint = true;

    @Column(name = "is_dropping_point", nullable = false)
    private boolean isDroppingPoint = true;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public Route getRoute() { return route; }
    public void setRoute(Route route) { this.route = route; }
    public Integer getStopOrder() { return stopOrder; }
    public void setStopOrder(Integer stopOrder) { this.stopOrder = stopOrder; }
    public String getStopName() { return stopName; }
    public void setStopName(String stopName) { this.stopName = stopName; }
    public String getCityName() { return cityName; }
    public void setCityName(String cityName) { this.cityName = cityName; }
    public Double getLatitude() { return latitude; }
    public void setLatitude(Double latitude) { this.latitude = latitude; }
    public Double getLongitude() { return longitude; }
    public void setLongitude(Double longitude) { this.longitude = longitude; }
    public Integer getArrivalOffsetMinutes() { return arrivalOffsetMinutes; }
    public void setArrivalOffsetMinutes(Integer arrivalOffsetMinutes) { this.arrivalOffsetMinutes = arrivalOffsetMinutes; }
    public boolean isBoardingPoint() { return isBoardingPoint; }
    public void setBoardingPoint(boolean boardingPoint) { isBoardingPoint = boardingPoint; }
    public boolean isDroppingPoint() { return isDroppingPoint; }
    public void setDroppingPoint(boolean droppingPoint) { isDroppingPoint = droppingPoint; }
}

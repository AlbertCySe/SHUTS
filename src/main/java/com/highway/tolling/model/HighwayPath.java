package com.highway.tolling.model;

import jakarta.persistence.*;

/** The shape of a highway, encoded by Road. Kept out of Highway because it is large and rarely needed. */
@Entity
@Table(name = "highway_paths")
public class HighwayPath {

    @Id
    private Long highwayId;

    @Column(nullable = false, columnDefinition = "longtext")
    private String points;

    protected HighwayPath() {
    }

    public HighwayPath(Long highwayId, String points) {
        this.highwayId = highwayId;
        this.points = points;
    }

    public Long getHighwayId() { return highwayId; }
    public String getPoints() { return points; }
}

package com.highway.tolling.repository;

import com.highway.tolling.model.HighwayPath;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HighwayPathRepository extends JpaRepository<HighwayPath, Long> {
}

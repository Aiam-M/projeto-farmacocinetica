package com.pkdose.repo;

import com.pkdose.domain.Calculo;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CalculoRepository extends JpaRepository<Calculo, Integer> {
    Page<Calculo> findByDrugId(Integer drugId, Pageable pageable);
}

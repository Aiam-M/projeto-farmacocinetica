package com.pkdose.repo;

import com.pkdose.domain.Drug;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface DrugRepository extends JpaRepository<Drug, Integer>, JpaSpecificationExecutor<Drug> {
    Optional<Drug> findByNomeNormalizado(String nomeNormalizado);
    boolean existsByNomeNormalizado(String nomeNormalizado);
}

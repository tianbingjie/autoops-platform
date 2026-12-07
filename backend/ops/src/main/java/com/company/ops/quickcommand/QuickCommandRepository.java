package com.company.ops.quickcommand;
import java.util.List;import org.springframework.data.jpa.repository.*;import org.springframework.data.repository.query.Param;
public interface QuickCommandRepository extends JpaRepository<QuickCommand,Long>{boolean existsByCreatedByAndName(String actor,String name);@Query("select q from QuickCommand q where q.shared=true or q.createdBy=:actor order by q.name")List<QuickCommand> visible(@Param("actor")String actor);}

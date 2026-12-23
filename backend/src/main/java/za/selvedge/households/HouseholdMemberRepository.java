package za.selvedge.households;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface HouseholdMemberRepository extends JpaRepository<HouseholdMember, HouseholdMember.Key> {

    List<HouseholdMember> findByHouseholdId(UUID householdId);

    List<HouseholdMember> findByHouseholdIdIn(Collection<UUID> householdIds);

    Optional<HouseholdMember> findByClientId(UUID clientId);

    List<HouseholdMember> findByClientIdIn(Collection<UUID> clientIds);

    void deleteByHouseholdId(UUID householdId);
}

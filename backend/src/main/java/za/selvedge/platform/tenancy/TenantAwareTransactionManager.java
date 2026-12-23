package za.selvedge.platform.tenancy;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;

import org.springframework.orm.jpa.EntityManagerHolder;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Starts every database transaction by telling Postgres which firm it is working for.
 *
 * <p>The setting is transaction-local ({@code set_config(..., true)}), so it cannot leak to the
 * next borrower of a pooled connection. When no firm is known the setting is empty and the
 * row-level security policies hide every firm-owned row.
 */
public class TenantAwareTransactionManager extends JpaTransactionManager {

    public TenantAwareTransactionManager(EntityManagerFactory emf) {
        super(emf);
    }

    @Override
    protected void doBegin(Object transaction, TransactionDefinition definition) {
        super.doBegin(transaction, definition);
        EntityManagerHolder holder =
                (EntityManagerHolder) TransactionSynchronizationManager.getResource(obtainEntityManagerFactory());
        if (holder == null) {
            throw new IllegalStateException("No EntityManager bound after transaction begin");
        }
        EntityManager em = holder.getEntityManager();
        String firmId = TenantContext.currentFirmId().map(Object::toString).orElse("");
        em.createNativeQuery("select set_config('app.firm_id', :firm, true)")
                .setParameter("firm", firmId)
                .getSingleResult();
    }
}

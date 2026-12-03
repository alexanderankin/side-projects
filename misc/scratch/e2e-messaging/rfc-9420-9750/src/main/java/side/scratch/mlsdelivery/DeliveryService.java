package side.scratch.mlsdelivery;

import java.util.List;

public interface DeliveryService {
    void createGroup(String groupId, String creator);

    void publishKeyPackage(String device, String wire);

    /**
     * Atomically takes the available KeyPackage, or returns null.
     */
    String takeKeyPackage(String device);

    /**
     * Returns false when the sender or epoch is stale. Exact retries return the original success.
     */
    boolean publish(String groupId, Publication publication);

    List<Delivery> poll(String device, long after);
}

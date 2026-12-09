package com.smartdup.calibration;

/**
 * Integrity snapshot of the active production embedding store taken during a
 * real-embedding evaluation. No value here is written back to the database.
 */
public record EmbeddingCoverage(String model,
                                int expectedDimensions,
                                int customers,
                                int totalEmbeddingRows,
                                int activeProductionRows,
                                int customersWithActiveProductionEmbedding,
                                int customersMissingActiveProductionEmbedding,
                                int duplicateActiveCustomers,
                                int wrongModelRows,
                                int wrongDimensionRows,
                                int invalidVectorRows,
                                int invalidHashRows) {

    public boolean complete() {
        return customersWithActiveProductionEmbedding == customers
                && customersMissingActiveProductionEmbedding == 0
                && duplicateActiveCustomers == 0
                && wrongModelRows == 0
                && wrongDimensionRows == 0
                && invalidVectorRows == 0
                && invalidHashRows == 0;
    }
}

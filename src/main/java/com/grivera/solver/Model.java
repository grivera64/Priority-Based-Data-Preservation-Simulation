package com.grivera.solver;

public interface Model {
    void run();
    void run(int episodes);
    long getTotalValue();
    long getTotalCost();
    long getTotalProfit();
    int getTotalPackets();
    void printRoute();
}
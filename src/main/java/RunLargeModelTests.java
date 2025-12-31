import com.grivera.solver.ILPModel;
import com.grivera.solver.ILPWeightedModel;

import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.util.Date;
import java.util.StringJoiner;
import java.util.logging.ConsoleHandler;
import java.util.logging.FileHandler;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;

import com.grivera.generator.Network;
import com.grivera.generator.SensorNetwork;
import com.grivera.solver.Model;
import com.grivera.solver.PriorityGreedyModel;

// Test started at Nov 6 2025
// Test continued at Nov 29 2025
public class RunLargeModelTests {
    public static Logger logger = Logger.getLogger(RunModelTests.class.getName());
    private static final String testID = String.format("%s-%s",
            LocalDate.now().format(DateTimeFormatter.ofPattern("YYYY-MM-dd")),
            LocalTime.now().format(DateTimeFormatter.ofPattern("HH-mm")));

    public static void main(String[] args) {
        String baseDir = prepareDirectory();
        String networkName;
        String fileName;
        Network network;

        // Model greedy, ilp, ilpWeighted;
        Model greedy;
        ILPModel ilp;
        ILPWeightedModel ilpWeighted;
        int minCapacity;
        for (int number = 1; number <= 20; number++) {
            networkName = String.format("network_%02d", number);

            // Generate the network
            logger.info(String.format("Creating %s...", networkName));
            network = SensorNetwork.of(
                    20_000, 20_000, // 20,000 x 20,000 area
                    1_000, 2_500,   // 1000 nodes with 2,500m transmission range
                    // 1_000, 250,  // 1000 nodes with 250m transmission range // this one doesn't ever become connected 
                    500, 100,       // 50 DNs with 100 generated packets each
                    500, 100,       // 50 SNs with 100 storage units each
                    500_000,        // Battery Capacity of 500_000 microJ
                    1, 100);        // Bind the value between [1, 100]
            minCapacity = findMinEnergy(network, networkName);
            if (minCapacity == -1) {
                System.err.println("Find min energy failed!");
                System.exit(1);
            }
            network.setBatteryCapacity(minCapacity);
            logger.info(String.format("Created %s", networkName));

            network.save(String.format("%s/networks/%s.sn", baseDir, networkName));
            logger.info(String.format("Saved %s", networkName));

            for (int packetCount = 50; packetCount <= 80; packetCount += 10) {
                writeTo(String.format("%s/packets/%d_packets.txt", baseDir, packetCount),
                        String.format("#\t%s", networkName),
                        "# packets collected\tvalue collected\tcost collected\ttime duration");
            }

            // Set 20% MFE
            network.setBatteryCapacity(minCapacity / 5);
            for (int packets = 50; packets <= 100; packets += 10) {
                network.setOverflowPackets(packets);

                // Generate the models
                logger.info(String.format("Running models at packets = %d ...", packets));

                // Record the model results
                fileName = String.format("%s/packets/%d_packets.txt", baseDir, packets);
                writeTo(fileName, String.format("# [START] %s", networkName)); 

                logger.finer("\tSkipping PriorityGreedyModel...");
                // logger.finer("\tRunning PriorityGreedyModel...");
                // greedy = new PriorityGreedyModel(network);
                // double greedyDuration = -System.nanoTime();
                // greedy.run();
                // greedyDuration += System.nanoTime();
                // greedyDuration /= 1_000_000;
                // logger.log(Level.FINE, String.format("\tGreedy Time: %.2f ms", greedyDuration));
                // logger.finer("\tDone!");
                double greedyDuration = -1;
                // writeTo(fileName, greedy.getTotalPackets(), greedy.getTotalValue(), greedy.getTotalCost(),
                writeTo(fileName, -1, -1, -1,
                        greedyDuration); 

                logger.finer("\tRunning ILPModel...");
                ilp = new ILPModel(network);
                double mfDuration = -System.nanoTime();
                ilp.run();
                mfDuration += System.nanoTime();
                mfDuration /= 1_000_000;
                logger.log(Level.FINE, String.format("\tMF Time: %.2f ms", mfDuration));
                logger.finer("\tDone!");

                logger.finest("\tParsing ILPModel...");
                ilp.parseIlp();
                logger.info(String.format("\t\tTotal Packets = %d", ilp.getTotalPackets()));
                logger.info(String.format("\t\tTotal Value = %d", ilp.getTotalValue()));
                logger.info(String.format("\t\tTotal Cost = %d", ilp.getTotalCost()));
                logger.finest("\tDone!");

                writeTo(fileName, ilp.getTotalPackets(), ilp.getTotalValue(), ilp.getTotalCost(), mfDuration); 

                logger.finer("\tRunning ILPWeightedModel...");
                ilpWeighted = new ILPWeightedModel(network);
                double mwfDuration = -System.nanoTime();
                ilpWeighted.run();
                mwfDuration += System.nanoTime();
                mwfDuration /= 1_000_000;
                logger.log(Level.FINE, String.format("\tMWF Time: %.2f ms", mwfDuration));
                logger.finer("\tDone!");

                logger.finest("\tParsing ILPWeightedModel...");
                ilpWeighted.parseIlp();
                logger.info(String.format("\t\tTotal Packets = %d", ilpWeighted.getTotalPackets()));
                logger.info(String.format("\t\tTotal Value = %d", ilpWeighted.getTotalValue()));
                logger.info(String.format("\t\tTotal Cost = %d", ilpWeighted.getTotalCost()));
                logger.finest("\tDone!");

                writeTo(fileName, ilpWeighted.getTotalPackets(), ilpWeighted.getTotalValue(),
                        ilpWeighted.getTotalCost(), mwfDuration);

                logger.info("Ran models");

                writeTo(fileName, String.format("# [END] %s", networkName));

                // // Record the model results
                // fileName = String.format("%s/packets/%d_packets.txt", baseDir, packets);
                // writeTo(fileName, String.format("# [START] %s", networkName));
                // // writeTo(fileName, greedy.getTotalPackets(), greedy.getTotalValue(), greedy.getTotalCost(),
                // writeTo(fileName, -1, -1, -1,
                //         greedyDuration);
                // writeTo(fileName, ilp.getTotalPackets(), ilp.getTotalValue(), ilp.getTotalCost(), mfDuration);
                // writeTo(fileName, ilpWeighted.getTotalPackets(), ilpWeighted.getTotalValue(),
                //         ilpWeighted.getTotalCost(), mwfDuration);
                // writeTo(fileName, String.format("# [END] %s", networkName));
            }
        }

    }

    public static String prepareDirectory() {
        // Choose a unique directory name
        String baseDir = String.format("./data/large/%s", testID);

        // Create the data folder and .txt files
        String text;
        try {
            // text = "We randomly generate 100 sensor nodes in a field of 2000m × 2000m, and set the transmission range as 100m. Let's set the value of data packets at each source node as random number in [1, 100], each data item is 400 bytes.";
            text = "We randomly generate 1,000 sensor nodes in a field of 2000m × 2000m, and set the transmission range as 2,500m. Let's set the value of data packets at each source node as random number in [1, 100], each data item is 400 bytes.";
            Files.createDirectories(Path.of(baseDir, "networks"));
            writeTo(String.format("%s/networks/info.txt", baseDir), text);

            text = "Vary DNs with different overflow packet counts (50, 60, 70, 80, 90, 100) at 20% of their energy [packets, values, cost, value/cost ratio, time duration]";
            Files.createDirectories(Path.of(baseDir, "packets"));
            writeTo(String.format("%s/packets/info.txt", baseDir), text);
        } catch (IOException e) {
            e.printStackTrace();
            System.exit(1);
        }

        logger.setUseParentHandlers(false);
        logger.setLevel(Level.ALL);
        try {
            // var formatter = new SimpleFormatter();
            SimpleFormatter formatter = new SimpleFormatter() {
                private static SimpleDateFormat formatter = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS");

                @Override
                public synchronized String format(LogRecord record) {
                    // Manually construct the string: [LoggerName | Level] Message\n
                    String loggerName = record.getLoggerName();
                    // Shorten the logger name for readability if needed
                    if (loggerName.contains(".")) {
                        loggerName = loggerName.substring(loggerName.lastIndexOf(".") + 1);
                    }

                    String levelName = record.getLevel().getLocalizedName();
                    String message = formatMessage(record);
                    String newLine = System.getProperty("line.separator");

                    return String.format("[%13s | %s | %-6s] %s%s",
                            loggerName,
                            formatter.format(new Date(record.getMillis())),
                            levelName,
                            message,
                            newLine);
                }
            };

            // File handler
            Handler handler = new FileHandler(String.format("%s/run_model_tests.log", baseDir));
            handler.setLevel(Level.ALL);
            handler.setFormatter(formatter);
            logger.addHandler(handler);

            handler = new ConsoleHandler();
            handler.setLevel(Level.ALL);
            handler.setFormatter(formatter);
            logger.addHandler(handler);
        } catch (IOException e) {
            e.printStackTrace();
        }

        return baseDir;
    }

    public static int findMinEnergy(Network network, String networkName) {
        if (!network.isConnected()) {
            throw new IllegalArgumentException("network must be connected");
        }

        logger.log(Level.FINE, String.format("[DEBUG %s]", networkName));

        int left = 0;
        int right = Integer.MAX_VALUE;

        int mid;
        int solution = -1;
        while (left <= right) {
            mid = left + (right - left) / 2;
            network.setBatteryCapacity(mid);
            if (network.isMaxFeasible()) {
                logger.log(Level.FINE, String.format("\t(possible) solution = %d", mid));
                solution = mid;
                right = mid - 1;
            } else {
                left = mid + 1;
            }
        }
        return solution;
    }

    public static void writeTo(String fileName, Number... data) {
        try (PrintWriter pw = new PrintWriter(new FileWriter(fileName, true))) {
            StringJoiner sj = new StringJoiner("\t");
            for (Number d : data) {
                sj.add(d.toString());
            }
            pw.println(sj.toString());
        } catch (IOException e) {
            e.printStackTrace();
            System.exit(1);
        }
    }

    public static void writeTo(String fileName, String... data) {
        try (PrintWriter pw = new PrintWriter(new FileWriter(fileName, true))) {
            for (String d : data) {
                pw.println(d);
            }
        } catch (IOException e) {
            e.printStackTrace();
            System.exit(1);
        }
    }
}

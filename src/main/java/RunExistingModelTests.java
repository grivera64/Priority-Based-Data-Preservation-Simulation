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
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;

import com.grivera.generator.Network;
import com.grivera.generator.SensorNetwork;
import com.grivera.solver.Model;
import com.grivera.solver.PriorityGreedyModel;

// Test started at Nov 4 2025
public class RunExistingModelTests {
    public static Logger logger = Logger.getLogger(RunModelTests.class.getName());

    public static void main(String[] args) {
        String baseDir = prepareDirectory();
        String networkName;
        String networkFileName;
        String fileName;
        Network network;

        Model greedy, ilp, ilpWeighted;
        int minCapacity;
        for (int number = 1; number <= 20; number++) {
            networkName = String.format("network_%02d", number);
            networkFileName = String.format("%s/networks/%s.sn", baseDir, networkName);

            // Generate the network
            logger.info(String.format("Opening %s...", networkName));
            network = SensorNetwork.from(networkFileName);
            logger.info(String.format("Opened %s", networkName));

            // Set 20% MFE and m_i = 50
            minCapacity = network.getBatteryCapacity();
            network.setBatteryCapacity(minCapacity / 5);
            network.setStorageCapacity(50);
            logger.fine("\"\"\"\n" + network.toString() + "\n\"\"\"");

            for (int packetCount = 50; packetCount <= 80; packetCount += 10) {
                writeTo(String.format("%s/packets/rerun_%02d_packets.txt", baseDir, packetCount),
                        String.format("#\t%s", networkName),
                        "# packets collected\tvalue collected\tcost collected\ttime duration");
            }

            network.setStorageCapacity(50);
            for (int packets = 50; packets <= 100; packets += 10) {
                network.setOverflowPackets(packets);

                // Generate the models
                logger.info(String.format("Running models at packets = %d ...", packets));

                greedy = new PriorityGreedyModel(network);
                double greedyDuration = -System.nanoTime();
                greedy.run();
                greedyDuration += System.nanoTime();
                greedyDuration /= 1_000_000;
                logger.log(Level.FINE, String.format("\tGreedy Time: %.2f ms", greedyDuration));

                ilp = new ILPModel(network);
                double mfDuration = -System.nanoTime();
                ilp.run();
                mfDuration += System.nanoTime();
                mfDuration /= 1_000_000;
                logger.log(Level.FINE, String.format("\tMF Time: %.2f ms", mfDuration));

                ilpWeighted = new ILPWeightedModel(network);
                double mwfDuration = -System.nanoTime();
                ilpWeighted.run();
                mwfDuration += System.nanoTime();
                mwfDuration /= 1_000_000;
                logger.log(Level.FINE, String.format("\tMWF Time: %.2f ms", mwfDuration));

                logger.info("Ran models");

                // Record the model results
                fileName = String.format("%s/packets/rerun_%02d_packets.txt", baseDir, packets);
                writeTo(fileName, String.format("# [START] %s", networkName));
                writeTo(fileName, greedy.getTotalPackets(), greedy.getTotalValue(), greedy.getTotalCost(),
                        greedyDuration);
                writeTo(fileName, ilp.getTotalPackets(), ilp.getTotalValue(), ilp.getTotalCost(), mfDuration);
                writeTo(fileName, ilpWeighted.getTotalPackets(), ilpWeighted.getTotalValue(),
                        ilpWeighted.getTotalCost(), mwfDuration);
                writeTo(fileName, String.format("# [END] %s", networkName));
            }
        }

    }

    public static String prepareDirectory() {
        // Choose an existing directory name
        // Example: ./data/test-id;
        String baseDir = IO.readln("Base Dir > ");

        // Verify data exists in:
        // - baseDir
        // - baseDir/packets
        // - baseDir/networks
        boolean dirExists = Files.exists(Path.of(baseDir)) &&
            Files.exists(Path.of(baseDir, "packets")) &&
            Files.exists(Path.of(baseDir, "networks"));
        if (!dirExists) {
            System.err.println("Required directories do not exist.");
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
            Handler handler = new FileHandler(String.format("%s/rerun_model_tests.log", baseDir));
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

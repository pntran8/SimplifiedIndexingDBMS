import java.io.File;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;

public class IndexManager {
    private static final String DATASET_DIR = "Project2Dataset";
    private static final int RECORD_SIZE = 40;
    private static final int MAX_VALUE = 5000; //RandomV is between 0001 and 5000

    private HashMap<Integer, ArrayList<RecordLocation>> hashIndex; //key = RandomV, value = every location with that RandomV
    private ArrayList<RecordLocation>[] arrayIndex; //slot (RandomV - 1) holds every location with that RandomV
    private boolean indexesBuilt; //have we run CREATE INDEX yet
    private int filesRead; //how many data files (blocks) the current query had to touch

    public IndexManager() {
        this.hashIndex = null;
        this.arrayIndex = null;
        this.indexesBuilt = false;
        this.filesRead = 0;
    }

    /**
     * builds the hash-based and array-based indexes on RandomV
     * the data files are only read ONCE and both indexes are filled at the same time
     */
    @SuppressWarnings("unchecked")
    public void CREATE_INDEX() {
        // 1. start with fresh, empty structures
        hashIndex = new HashMap<>();
        arrayIndex = new ArrayList[MAX_VALUE];
        for (int i = 0; i < MAX_VALUE; i++) { //every slot starts with an empty list of locations
            arrayIndex[i] = new ArrayList<>();
        }

        // 2. go over each file, and each record in the file
        File[] dataFiles = getDataFiles();
        for (File dataFile : dataFiles) {
            int fileId = getFileId(dataFile);

            try {
                byte[] content = Files.readAllBytes(dataFile.toPath()); //the whole block in memory

                for (int offset = 0; offset + RECORD_SIZE <= content.length; offset += RECORD_SIZE) {
                    String record = new String(content, offset, RECORD_SIZE, StandardCharsets.UTF_8);
                    int randomV = extractRandomV(record);

                    if (randomV < 1 || randomV > MAX_VALUE) { //bad record, skip it
                        continue;
                    }

                    RecordLocation loc = new RecordLocation(fileId, offset);

                    // hash index: make the list the first time we see this value
                    hashIndex.computeIfAbsent(randomV, k -> new ArrayList<>()).add(loc);

                    // array index: value i goes in slot i-1 (array starts at 0, values start at 1)
                    arrayIndex[randomV - 1].add(loc);
                }
            } catch (Exception e) {
                System.out.println("Could not read file " + dataFile.getName() + " from disk");
            }
        }

        indexesBuilt = true;
        System.out.print("The hash-based and array-based indexes are built successfully"); //Main prints the "ready" sentence right after this
    }

    /**
     * SELECT * FROM Project2Dataset WHERE RandomV = v
     * Uses the hash-based index if it exists, otherwise a full table scan
     * @param v     The value we are looking for
     */
    public void SELECT_EQUAL(int v) {
        filesRead = 0;
        ArrayList<String> results;
        String method;

        long start = System.nanoTime();

        if (indexesBuilt) {
            method = "Hash-based index";
            ArrayList<RecordLocation> locs = hashIndex.get(v); //null if the value is not in the dataset
            results = fetchRecords(locs);
        } else {
            method = "Table Scan";
            results = scanTable("=", v, 0);
        }

        long end = System.nanoTime();
        printResults(results, method, (end - start) / 1000000.0);
    }

    /**
     * SELECT * FROM Project2Dataset WHERE RandomV > v1 AND RandomV < v2
     * Uses the array-based index if it exists, otherwise a full table scan
     * @param v1    The lower bound (not included)
     * @param v2    The upper bound (not included)
     */
    public void SELECT_RANGE(int v1, int v2) {
        filesRead = 0;
        ArrayList<String> results;
        String method;

        long start = System.nanoTime();

        if (indexesBuilt) {
            method = "Array-based index";

            // only walk the slots between the bounds, and stay inside the array
            int low = Math.max(v1 + 1, 1);
            int high = Math.min(v2 - 1, MAX_VALUE);

            ArrayList<RecordLocation> locs = new ArrayList<>();
            for (int value = low; value <= high; value++) {
                locs.addAll(arrayIndex[value - 1]);
            }
            results = fetchRecords(locs);
        } else {
            method = "Table Scan";
            results = scanTable("RANGE", v1, v2);
        }

        long end = System.nanoTime();
        printResults(results, method, (end - start) / 1000000.0);
    }

    /**
     * SELECT * FROM Project2Dataset WHERE RandomV != v
     * Indexes are NEVER used for this one, so it is always a full table scan
     * @param v     The value we do not want
     */
    public void SELECT_NOT_EQUAL(int v) {
        filesRead = 0;

        long start = System.nanoTime();
        ArrayList<String> results = scanTable("!=", v, 0);
        long end = System.nanoTime();

        printResults(results, null, (end - start) / 1000000.0);
    }

    /**
     * Gets every data file in the dataset directory, in file number order
     * @return  An array of the data files (empty if the directory is missing)
     */
    private File[] getDataFiles() {
        File dir = new File(DATASET_DIR);
        File[] files = dir.listFiles((d, name) -> name.endsWith(".txt"));

        if (files == null) { //directory not found
            System.out.println("Could not find the " + DATASET_DIR + " directory.");
            return new File[0];
        }

        Arrays.sort(files, (a, b) -> Integer.compare(getFileId(a), getFileId(b)));
        return files;
    }

    /**
     * Pulls the file number out of a file name, like F07.txt -> 7
     * @param file  The data file
     * @return      The file (block) number
     */
    private int getFileId(File file) {
        String digits = file.getName().replaceAll("[^0-9]", "");
        return Integer.parseInt(digits);
    }

    /**
     * Finds the file on disk for a given file number
     * @param fileId    The file (block) number
     * @return          The File object for it
     */
    private File getFile(int fileId) {
        File file = new File(DATASET_DIR, "F" + String.format("%02d", fileId) + ".txt"); //two digits like F07.txt
        if (!file.exists()) {
            file = new File(DATASET_DIR, "F" + fileId + ".txt"); //in case the files are named like F7.txt
        }
        return file;
    }

    /**
     * Gets the RandomV value out of a record. A record looks like:
     * Fi-Recj, Namej, addressj, RandomV...
     * @param record    The 40 byte record as a String
     * @return          The RandomV value, or -1 if it could not be read
     */
    private int extractRandomV(String record) {
        int lastComma = record.lastIndexOf(','); //RandomV is after the last comma
        if (lastComma == -1) {
            return -1;
        }

        String valueStr = record.substring(lastComma + 1).replace(".", "").trim(); //drop the "..." padding

        try {
            return Integer.parseInt(valueStr);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /**
     * Reads ONLY the needed records from disk using the stored locations.
     * Keeps track of how many different files we touched
     * @param locs  The record locations (can be null if there were none)
     * @return      The content of each record
     */
    private ArrayList<String> fetchRecords(ArrayList<RecordLocation> locs) {
        ArrayList<String> results = new ArrayList<>();
        HashSet<Integer> filesTouched = new HashSet<>(); //a file counts once, no matter how many records we take from it

        if (locs != null) {
            for (RecordLocation loc : locs) {
                try (RandomAccessFile raf = new RandomAccessFile(getFile(loc.getFileId()), "r")) {
                    byte[] recordBytes = new byte[RECORD_SIZE];
                    raf.seek(loc.getOffset()); //jump straight to the record, no scanning
                    raf.readFully(recordBytes);

                    results.add(new String(recordBytes, StandardCharsets.UTF_8));
                    filesTouched.add(loc.getFileId());
                } catch (Exception e) {
                    System.out.println("Could not read record at " + loc + " from disk.");
                }
            }
        }

        filesRead = filesTouched.size();
        return results;
    }

    /**
     * Full table scan: reads every file, checks every record against the condition
     * @param op    "=", "!=", or "RANGE"
     * @param v1    The value (or the lower bound for RANGE)
     * @param v2    The upper bound for RANGE, ignored otherwise
     * @return      The content of every record that matched
     */
    private ArrayList<String> scanTable(String op, int v1, int v2) {
        ArrayList<String> results = new ArrayList<>();

        File[] dataFiles = getDataFiles();
        for (File dataFile : dataFiles) {
            try {
                byte[] content = Files.readAllBytes(dataFile.toPath());
                filesRead++; //every file we open is one block read

                for (int offset = 0; offset + RECORD_SIZE <= content.length; offset += RECORD_SIZE) {
                    String record = new String(content, offset, RECORD_SIZE, StandardCharsets.UTF_8);
                    int randomV = extractRandomV(record);

                    if (matches(randomV, op, v1, v2)) {
                        results.add(record);
                    }
                }
            } catch (Exception e) {
                System.out.println("Could not read file " + dataFile.getName() + " from disk.");
            }
        }

        return results;
    }

    /**
     * Checks one RandomV value against the query condition
     * @param randomV   The value from the record
     * @param op        "=", "!=", or "RANGE"
     * @param v1        The value (or the lower bound for RANGE)
     * @param v2        The upper bound for RANGE, ignored otherwise
     * @return          True if the record should be returned
     */
    private boolean matches(int randomV, String op, int v1, int v2) {
        if (randomV == -1) { //bad record, never matches
            return false;
        }

        switch (op) {
            case "=":
                return randomV == v1;
            case "!=":
                return randomV != v1;
            case "RANGE":
                return randomV > v1 && randomV < v2;
            default:
                return false;
        }
    }

    /**
     * Prints out the query answer
     * @param results   The matching records
     * @param method    The index type used, "Table Scan", or null if we should not print it (!= query)
     * @param timeMs    How long the query took in milliseconds
     */
    private void printResults(ArrayList<String> results, String method, double timeMs) {
        for (String record : results) {
            System.out.println(record);
        }

        System.out.println(results.size() + " record(s) found");
        if (method != null) {
            System.out.println("Method used: " + method);
        }
        System.out.println("Time taken: " + String.format("%.3f", timeMs) + " ms");
        System.out.println("Data files read: " + filesRead);
    }
}

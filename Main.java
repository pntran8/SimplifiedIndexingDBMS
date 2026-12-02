import java.util.Scanner;

public class Main {
    static String READY_MSG = "Program is ready and waiting for user command\n";

    public static void main(String[] args) {
        // must scan for user inputs
        Scanner scanner = new Scanner(System.in);

        // initialize the index manager (no indexes exist yet)
        IndexManager indexMgr = new IndexManager();
        System.out.println(READY_MSG);

        while (true) {
            String userInput = scanner.nextLine();

            if (userInput.equalsIgnoreCase("EXIT")) {
                break;
            }

            // 4 cmds
            // 1. CREATE INDEX ON Project2Dataset (RandomV)
            // 2. SELECT * FROM Project2Dataset WHERE RandomV = v
            // 3. SELECT * FROM Project2Dataset WHERE RandomV > v1 AND RandomV < v2
            // 4. SELECT * FROM Project2Dataset WHERE RandomV != v

            // split on any amount of whitespace so extra spaces don't break us
            String[] cmd = userInput.trim().split("\\s+");

            try {
                if (cmd[0].equalsIgnoreCase("CREATE")) { //CREATE INDEX ON Project2Dataset (RandomV)
                    indexMgr.CREATE_INDEX();
                } else if (cmd[0].equalsIgnoreCase("SELECT")) {
                    // [6]: the operator: =, !=, or >
                    // [7]: v or v1
                    // [11]: v2 (range only)
                    switch (cmd[6]) {
                        case "=": //equality
                            indexMgr.SELECT_EQUAL(Integer.parseInt(cmd[7]));
                            break;
                        case "!=": //inequality
                            indexMgr.SELECT_NOT_EQUAL(Integer.parseInt(cmd[7]));
                            break;
                        case ">": //range
                            indexMgr.SELECT_RANGE(Integer.parseInt(cmd[7]), Integer.parseInt(cmd[11]));
                            break;
                        case "<": //other range option
                            indexMgr.SELECT_RANGE(0, Integer.parseInt(cmd[7]));
                            break;
                        default:
                            System.out.println("Command not recognized.");
                    }
                } else {
                    System.out.println("Command not recognized.");
                }
            } catch (Exception e) { //missing pieces or a value that isn't a number
                System.out.println("Command not recognized.");
            }

            System.out.print("\n\n" + READY_MSG);
            System.out.println("=======");
        }

        // close scanner
        scanner.close();
    }

}

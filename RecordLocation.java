public class RecordLocation {
    // A location is just "which file" + "where in that file does the record start"
    //1 file = 1 block = 100 records, and every record is 40 bytes

    private int fileId; //the file (block) number that holds the record
    private int offset; //the byte position the record begins at inside that file

    public RecordLocation(int fileId, int offset) {
        this.fileId = fileId;
        this.offset = offset;
    }

    //getters
    public int getFileId() {
        return fileId;
    }

    public int getOffset() {
        return offset;
    }

    @Override
    public String toString() {
        return "File " + fileId + ", offset " + offset;
    }
}

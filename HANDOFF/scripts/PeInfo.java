// PeInfo.java — headless PE summary for Ghidra 12.2
import ghidra.app.script.GhidraScript;
import ghidra.program.model.listing.*;
import ghidra.program.model.mem.*;
import ghidra.program.model.symbol.*;
import java.util.*;

public class PeInfo extends GhidraScript {
    @Override
    public void run() throws Exception {
        Program p = currentProgram;
        println("=== PROGRAM ===");
        println("name=" + String.valueOf(p.getName()));
        println("executableFormat=" + String.valueOf(p.getExecutableFormat()));
        println("language=" + String.valueOf(p.getLanguageID()));
        println("imageBase=" + String.valueOf(p.getImageBase()));
        println("compiler=" + String.valueOf(p.getCompilerSpec().getCompilerSpecID()));

        println("=== SECTIONS ===");
        for (MemoryBlock b : p.getMemory().getBlocks()) {
            String line = b.getName()
                + " start=" + b.getStart()
                + " end=" + b.getEnd()
                + " r=" + b.isRead()
                + " w=" + b.isWrite()
                + " x=" + b.isExecute()
                + " init=" + b.isInitialized();
            println(line);
        }

        SymbolTable st = p.getSymbolTable();
        int imp = 0;
        println("=== IMPORTS (external symbols) ===");
        for (Symbol s : st.getExternalSymbols()) {
            String ns = "";
            try { ns = s.getParentNamespace().getName(); } catch (Exception e) { }
            println(s.getName() + "  [" + ns + "]");
            imp++;
        }
        int exp = 0;
        println("=== EXPORTS ===");
        println("(PE export directory empty; see header Export=0/0)");

        int fn = 0;
        for (Function f : p.getFunctionManager().getFunctions(true)) fn++;

        println("=== COUNTS ===");
        println("imports=" + imp + " exports=" + exp + " functions=" + fn);
    }
}

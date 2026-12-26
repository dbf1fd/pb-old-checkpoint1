import Foundation
import UIKit
import Darwin
import MachO

// Local iOS tamper / environment check (release builds only; DEBUG + simulator skip).
enum Integrity {
    private static let JB_PATHS = [
        "/Applications/Cydia.app", "/Applications/Sileo.app", "/Applications/Zebra.app",
        "/Library/MobileSubstrate/MobileSubstrate.dylib", "/bin/bash", "/usr/sbin/sshd",
        "/etc/apt", "/private/var/lib/apt", "/usr/bin/ssh", "/var/jb",
        "/var/jb/Applications/Sileo.app", "/var/jb/usr/bin/ssh",
        "/var/jb/Library/MobileSubstrate/MobileSubstrate.dylib",
        "/var/jb/usr/lib/libsubstitute.dylib", "/var/jb/usr/lib/libellekit.dylib",
        "/var/jb/usr/bin/apt", "/var/jb/usr/bin/frida-server",
        "/usr/lib/libsubstrate.dylib", "/usr/lib/libhooker.dylib",
        "/usr/lib/libellekit.dylib", "/usr/bin/frida-server",
    ]

    private static let BAD_IMAGES = [
        "frida", "gadget", "substrate", "substitute", "cydia", "ellekit",
        "tweakinject", "libhooker", "palera1n", "dopamine", "xina", "taurine",
    ]

    private static func jbPaths() -> Bool {
        for p in JB_PATHS where FileManager.default.fileExists(atPath: p) { return true }
        return false
    }

    /* Inert by design since the .ipa stopped declaring cydia/sileo/zbra/filza in
       LSApplicationQueriesSchemes (AC-12): canOpenURL() returns false for
       undeclared schemes, so the jailbreak verdict comes from the filesystem,
       dyld image and dlsym checks instead of a plist that advertises them. */
    private static func jbSchemes() -> Bool {
        for s in ["cydia://", "sileo://", "zbra://", "filza://", "undecimus://", "xina://", "dopamine://"] {
            if let u = URL(string: s), UIApplication.shared.canOpenURL(u) { return true }
        }
        return false
    }

    private static func sandboxWritable() -> Bool {
        let p = "/private/jb_\(UUID().uuidString).txt"
        do {
            try "x".write(toFile: p, atomically: true, encoding: .utf8)
            try? FileManager.default.removeItem(atPath: p)
            return true
        } catch {
            return false
        }
    }

    private static func debuggerAttached() -> Bool {
        var info = kinfo_proc()
        var size = MemoryLayout<kinfo_proc>.stride
        var mib: [Int32] = [CTL_KERN, KERN_PROC, KERN_PROC_PID, getpid()]
        let r = mib.withUnsafeMutableBufferPointer { buf in
            sysctl(buf.baseAddress, UInt32(buf.count), &info, &size, nil, 0)
        }
        if r != 0 { return false }
        return (info.kp_proc.p_flag & P_TRACED) != 0
    }

    private static func fridaImages() -> Bool {
        let count = _dyld_image_count()
        for i in 0..<count {
            if let c = _dyld_get_image_name(i) {
                let s = String(cString: c).lowercased()
                for bad in BAD_IMAGES where s.contains(bad) { return true }
            }
        }
        return false
    }

    private static func fridaSymbols() -> Bool {
        guard let handle = dlopen(nil, RTLD_NOW) else { return false }
        defer { dlclose(handle) }
        for sym in ["frida_agent_main", "frida_on_exception", "MSHookFunction", "MSFindSymbol", "SubstrateHookFunction"] {
            let found = sym.withCString { dlsym(handle, $0) }
            if found != nil { return true }
        }
        return false
    }

    private static func envHooks() -> Bool {
        let e = ProcessInfo.processInfo.environment
        for k in ["DYLD_INSERT_LIBRARIES", "DYLD_FRAMEWORK_PATH", "DYLD_LIBRARY_PATH"] {
            if let v = e[k], !v.isEmpty { return true }
        }
        return false
    }

    static func ok() -> Bool {
        #if DEBUG
        return true
        #else
        #if targetEnvironment(simulator)
        return true
        #else
        if debuggerAttached() { return false }
        if envHooks() { return false }
        if fridaImages() { return false }
        if fridaSymbols() { return false }
        if jbPaths() { return false }
        if jbSchemes() { return false }
        if sandboxWritable() { return false }
        return true
        #endif
        #endif
    }
}

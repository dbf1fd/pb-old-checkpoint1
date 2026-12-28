#import "ROGProfileModel.h"
#import <zlib.h>

static NSData *ROGGzipCompress(NSData *input) {
    if (input.length == 0) return input;
    z_stream strm;
    memset(&strm, 0, sizeof(strm));
    if (deflateInit2(&strm, Z_DEFAULT_COMPRESSION, Z_DEFLATED, 15 + 16, 8, Z_DEFAULT_STRATEGY) != Z_OK) return nil;
    NSMutableData *out = [NSMutableData dataWithLength:MAX(64, (NSUInteger)deflateBound(&strm, (uLong)input.length))];
    strm.next_in = (Bytef *)input.bytes;
    strm.avail_in = (uInt)input.length;
    strm.next_out = (Bytef *)out.mutableBytes;
    strm.avail_out = (uInt)out.length;
    int status = deflate(&strm, Z_FINISH);
    deflateEnd(&strm);
    if (status != Z_STREAM_END) return nil;
    out.length = strm.total_out;
    return out;
}

static NSData *ROGGzipDecompress(NSData *input) {
    if (input.length == 0) return nil;
    z_stream strm;
    memset(&strm, 0, sizeof(strm));
    if (inflateInit2(&strm, 15 + 32) != Z_OK) return nil;
    NSMutableData *out = [NSMutableData dataWithLength:input.length * 4 + 256];
    strm.next_in = (Bytef *)input.bytes;
    strm.avail_in = (uInt)input.length;
    int status = Z_OK;
    while (status == Z_OK) {
        if (strm.total_out >= out.length) [out increaseLengthBy:MAX(1024, input.length * 2)];
        strm.next_out = (Bytef *)out.mutableBytes + strm.total_out;
        strm.avail_out = (uInt)(out.length - strm.total_out);
        status = inflate(&strm, Z_SYNC_FLUSH);
    }
    inflateEnd(&strm);
    if (status != Z_STREAM_END) return nil;
    out.length = strm.total_out;
    return out;
}

static NSString *ROGBase64UrlEncode(NSData *data) {
    NSString *b64 = [data base64EncodedStringWithOptions:0];
    b64 = [b64 stringByReplacingOccurrencesOfString:@"+" withString:@"-"];
    b64 = [b64 stringByReplacingOccurrencesOfString:@"/" withString:@"_"];
    return [b64 stringByReplacingOccurrencesOfString:@"=" withString:@""];
}

static NSData *ROGBase64UrlDecode(NSString *str) {
    NSString *s = [[str stringByReplacingOccurrencesOfString:@"-" withString:@"+"] stringByReplacingOccurrencesOfString:@"_" withString:@"/"];
    while (s.length % 4 != 0) s = [s stringByAppendingString:@"="];
    return [[NSData alloc] initWithBase64EncodedString:s options:NSDataBase64DecodingIgnoreUnknownCharacters];
}

static const uint32_t kTargetPalette[] = { 0xF59E0B, 0xFF234D, 0x00D8FF, 0x22C55E };

@implementation ROGTargetPoint
- (NSDictionary *)toDict {
    return @{ @"id": self.tid ?: @"p1", @"label": self.label ?: @"ยิง",
              @"color": @(self.colorHex), @"x": @(self.x), @"y": @(self.y) };
}
+ (instancetype)fromDict:(NSDictionary *)d {
    ROGTargetPoint *t = [[ROGTargetPoint alloc] init];
    t.tid = [d[@"id"] isKindOfClass:NSString.class] ? d[@"id"] : @"p1";
    t.label = [d[@"label"] isKindOfClass:NSString.class] ? d[@"label"] : @"ยิง";
    t.colorHex = d[@"color"] ? [d[@"color"] unsignedIntValue] : 0xF59E0B;
    t.x = d[@"x"] ? [d[@"x"] doubleValue] : 0.85;
    t.y = d[@"y"] ? [d[@"y"] doubleValue] : 0.63;
    return t;
}
@end

@implementation ROGMacroStep
+ (instancetype)tap:(NSString *)targetId ms:(NSInteger)ms {
    ROGMacroStep *s = [[ROGMacroStep alloc] init];
    s.type = ROGStepTypeTap; s.targetId = targetId; s.durationMs = MAX(1, ms);
    return s;
}
+ (instancetype)down:(NSString *)targetId {
    ROGMacroStep *s = [[ROGMacroStep alloc] init];
    s.type = ROGStepTypeDown; s.targetId = targetId; s.durationMs = 1;
    return s;
}
+ (instancetype)up:(NSString *)targetId {
    ROGMacroStep *s = [[ROGMacroStep alloc] init];
    s.type = ROGStepTypeUp; s.targetId = targetId; s.durationMs = 1;
    return s;
}
+ (instancetype)sleepMs:(NSInteger)ms {
    ROGMacroStep *s = [[ROGMacroStep alloc] init];
    s.type = ROGStepTypeSleep; s.durationMs = MAX(1, ms);
    return s;
}
- (NSDictionary *)toDict {
    NSMutableDictionary *m = [@{ @"type": @(self.type), @"ms": @(self.durationMs) } mutableCopy];
    if (self.targetId) m[@"tid"] = self.targetId;
    return m;
}
+ (instancetype)fromDict:(NSDictionary *)d {
    ROGMacroStep *s = [[ROGMacroStep alloc] init];
    s.type = (ROGStepType)[d[@"type"] integerValue];
    s.targetId = [d[@"tid"] isKindOfClass:NSString.class] ? d[@"tid"] : nil;
    s.durationMs = MAX(1, [d[@"ms"] integerValue]);
    return s;
}
@end

@implementation ROGTriggerProfile
- (instancetype)init {
    self = [super init];
    if (self) {
        _targets = [NSMutableArray array];
        _steps = [NSMutableArray array];
        _sizePt = 74.0;
        _alpha = 0.90;
        _repeatGapMs = 5;
        _colorHex = 0xA855F7;
        _enabled = YES;
    }
    return self;
}

- (NSInteger)totalDurationMs {
    NSInteger sum = 0;
    for (ROGMacroStep *s in self.steps) {
        if (s.type == ROGStepTypeTap || s.type == ROGStepTypeSleep) sum += MAX(1, s.durationMs);
    }
    return sum;
}

- (NSInteger)targetIndexForId:(NSString *)tid {
    if (!tid) return 0;
    for (NSInteger i = 0; i < (NSInteger)self.targets.count; i++) {
        if ([self.targets[i].tid isEqualToString:tid]) return i;
    }
    return 0;
}

- (ROGTargetPoint *)addNewTarget {
    NSInteger n = self.targets.count + 1;
    ROGTargetPoint *tp = [[ROGTargetPoint alloc] init];
    tp.tid = [NSString stringWithFormat:@"p%ld", (long)(n + (long)arc4random_uniform(900))];
    tp.label = [NSString stringWithFormat:@"%ld", (long)n];
    tp.colorHex = kTargetPalette[(n - 1) % 4];
    tp.x = MAX(0.18, 0.78 - n * 0.08);
    tp.y = 0.74;
    [self.targets addObject:tp];
    return tp;
}

- (NSDictionary *)toDict {
    NSMutableArray *tArr = [NSMutableArray array];
    for (ROGTargetPoint *t in self.targets) [tArr addObject:[t toDict]];
    NSMutableArray *sArr = [NSMutableArray array];
    for (ROGMacroStep *s in self.steps) [sArr addObject:[s toDict]];
    return @{
        @"id": self.pid ?: @"prof_1", @"name": self.name ?: @"โปรไฟล์",
        @"badge": self.badge ?: @"ยิง", @"enabled": @(self.enabled),
        @"mode": @(self.mode), @"gap": @(self.repeatGapMs),
        @"tx": @(self.triggerX), @"ty": @(self.triggerY),
        @"sz": @(self.sizePt), @"alpha": @(self.alpha),
        @"style": @(self.buttonStyle), @"color": @(self.colorHex),
        @"targets": tArr, @"steps": sArr
    };
}

+ (instancetype)fromDict:(NSDictionary *)d {
    ROGTriggerProfile *p = [[ROGTriggerProfile alloc] init];
    p.pid = [d[@"id"] isKindOfClass:NSString.class] ? d[@"id"] : @"prof_1";
    p.name = [d[@"name"] isKindOfClass:NSString.class] ? d[@"name"] : @"โปรไฟล์";
    p.badge = [d[@"badge"] isKindOfClass:NSString.class] ? d[@"badge"] : @"ยิง";
    p.enabled = d[@"enabled"] ? [d[@"enabled"] boolValue] : YES;
    p.mode = (ROGMacroMode)[d[@"mode"] integerValue];
    p.repeatGapMs = d[@"gap"] ? MAX(1, [d[@"gap"] integerValue]) : 5;
    p.triggerX = d[@"tx"] ? [d[@"tx"] doubleValue] : 0.84;
    p.triggerY = d[@"ty"] ? [d[@"ty"] doubleValue] : 0.22;
    p.sizePt = d[@"sz"] ? MAX(44.0, MIN(130.0, [d[@"sz"] doubleValue])) : 74.0;
    p.alpha = d[@"alpha"] ? MAX(0.05, MIN(1.0, [d[@"alpha"] doubleValue])) : 0.90;
    p.buttonStyle = (ROGButtonStyle)[d[@"style"] integerValue];
    p.colorHex = d[@"color"] ? [d[@"color"] unsignedIntValue] : 0xA855F7;
    if ([d[@"targets"] isKindOfClass:NSArray.class]) {
        for (NSDictionary *td in d[@"targets"]) [p.targets addObject:[ROGTargetPoint fromDict:td]];
    }
    if ([d[@"steps"] isKindOfClass:NSArray.class]) {
        for (NSDictionary *sd in d[@"steps"]) [p.steps addObject:[ROGMacroStep fromDict:sd]];
    }
    if (p.targets.count == 0) {
        ROGTargetPoint *t = [[ROGTargetPoint alloc] init];
        t.tid = @"p1"; t.label = @"ยิง"; t.colorHex = 0xF59E0B; t.x = 0.85; t.y = 0.63;
        [p.targets addObject:t];
    }
    if (p.steps.count == 0) [p.steps addObject:[ROGMacroStep tap:p.targets.firstObject.tid ms:50]];
    return p;
}

- (NSDictionary *)toAndroidApkDict {
    NSMutableArray *tArr = [NSMutableArray array];
    for (ROGTargetPoint *t in self.targets) {
        int32_t argb = (int32_t)(0xFF000000u | (t.colorHex & 0xFFFFFFu));
        [tArr addObject:@{ @"id": t.tid ?: @"p1", @"label": t.label ?: @"ยิง", @"color": @(argb), @"x": @(t.x), @"y": @(t.y) }];
    }
    NSMutableArray *sArr = [NSMutableArray array];
    for (ROGMacroStep *s in self.steps) {
        NSString *tName = (s.type == ROGStepTypeSleep) ? @"SLEEP" : (s.type == ROGStepTypeDown ? @"DOWN" : (s.type == ROGStepTypeUp ? @"UP" : @"TAP"));
        NSMutableDictionary *sd = [@{ @"type": tName, @"durationMs": @(MAX(1, s.durationMs)) } mutableCopy];
        if (s.targetId.length > 0 && s.type != ROGStepTypeSleep) sd[@"targetId"] = s.targetId;
        [sArr addObject:sd];
    }
    // Map iOS mode (0=Hold,1=Once,2=Toggle) -> Android mode (0=Once,1=Hold,2=Toggle)
    NSInteger apkMode = (self.mode == ROGMacroModeOnce) ? 0 : (self.mode == ROGMacroModeHoldRepeat ? 1 : 2);
    int32_t argbCol = (int32_t)(0xFF000000u | (self.colorHex & 0xFFFFFFu));
    ROGTargetPoint *firstT = self.targets.firstObject;
    return @{
        @"id": self.pid ?: @"prof_1",
        @"name": self.name ?: @"โปรไฟล์",
        @"badge": self.badge ?: @"ยิง",
        @"enabled": @(self.enabled),
        @"showButton": @YES,
        @"triggerX": @(self.triggerX),
        @"triggerY": @(self.triggerY),
        @"targetX": @(firstT ? firstT.x : 0.85),
        @"targetY": @(firstT ? firstT.y : 0.63),
        @"sizeDp": @((NSInteger)round(self.sizePt)),
        @"alpha": @(self.alpha),
        @"color": @(argbCol),
        @"buttonStyle": @(self.buttonStyle),
        @"mode": @(apkMode),
        @"repeatGapMs": @(MAX(1, self.repeatGapMs)),
        @"targets": tArr,
        @"steps": sArr
    };
}

+ (instancetype)fromAndroidApkDict:(NSDictionary *)d {
    // Detect iOS short format vs Android APK format
    if (d[@"sz"] != nil || d[@"tx"] != nil) return [self fromDict:d];
    ROGTriggerProfile *p = [[ROGTriggerProfile alloc] init];
    p.pid = [NSString stringWithFormat:@"prof_imp_%ld_%u", (long)NSDate.date.timeIntervalSince1970, arc4random_uniform(9999)];
    p.name = [d[@"name"] isKindOfClass:NSString.class] && [d[@"name"] length] > 0 ? d[@"name"] : @"นำเข้า";
    p.badge = [d[@"badge"] isKindOfClass:NSString.class] && [d[@"badge"] length] > 0 ? d[@"badge"] : (p.name.length > 6 ? [p.name substringToIndex:6] : p.name);
    p.enabled = YES;
    NSInteger apkMode = d[@"mode"] ? [d[@"mode"] integerValue] : 1;
    p.mode = (apkMode == 0) ? ROGMacroModeOnce : (apkMode == 2 ? ROGMacroModeToggleLoop : ROGMacroModeHoldRepeat);
    p.repeatGapMs = d[@"repeatGapMs"] ? MAX(1, [d[@"repeatGapMs"] integerValue]) : 5;
    p.triggerX = d[@"triggerX"] ? MAX(0.02, MIN(0.98, [d[@"triggerX"] doubleValue])) : 0.84;
    p.triggerY = d[@"triggerY"] ? MAX(0.02, MIN(0.98, [d[@"triggerY"] doubleValue])) : 0.22;
    p.sizePt = d[@"sizeDp"] ? MAX(44.0, MIN(130.0, [d[@"sizeDp"] doubleValue])) : 74.0;
    p.alpha = d[@"alpha"] ? MAX(0.05, MIN(1.0, [d[@"alpha"] doubleValue])) : 0.90;
    p.buttonStyle = d[@"buttonStyle"] ? (ROGButtonStyle)MAX(0, MIN(4, [d[@"buttonStyle"] integerValue])) : ROGButtonStyleRing;
    p.colorHex = d[@"color"] ? ((uint32_t)[d[@"color"] longLongValue] & 0xFFFFFFu) : 0xA855F7;

    if ([d[@"targets"] isKindOfClass:NSArray.class]) {
        for (NSDictionary *td in d[@"targets"]) {
            if (![td isKindOfClass:NSDictionary.class]) continue;
            ROGTargetPoint *tp = [[ROGTargetPoint alloc] init];
            tp.tid = [td[@"id"] isKindOfClass:NSString.class] ? td[@"id"] : @"p1";
            tp.label = [td[@"label"] isKindOfClass:NSString.class] ? td[@"label"] : @"ยิง";
            tp.colorHex = td[@"color"] ? ((uint32_t)[td[@"color"] longLongValue] & 0xFFFFFFu) : 0xF59E0B;
            tp.x = td[@"x"] ? MAX(0.02, MIN(0.98, [td[@"x"] doubleValue])) : 0.85;
            tp.y = td[@"y"] ? MAX(0.02, MIN(0.98, [td[@"y"] doubleValue])) : 0.63;
            [p.targets addObject:tp];
        }
    }
    if (p.targets.count == 0) {
        ROGTargetPoint *tp = [[ROGTargetPoint alloc] init];
        tp.tid = @"p1"; tp.label = @"ยิง"; tp.colorHex = 0xF59E0B;
        tp.x = d[@"targetX"] ? [d[@"targetX"] doubleValue] : 0.85;
        tp.y = d[@"targetY"] ? [d[@"targetY"] doubleValue] : 0.63;
        [p.targets addObject:tp];
    }
    if ([d[@"steps"] isKindOfClass:NSArray.class]) {
        for (NSDictionary *sd in d[@"steps"]) {
            if (![sd isKindOfClass:NSDictionary.class]) continue;
            NSInteger ms = sd[@"durationMs"] ? MAX(1, [sd[@"durationMs"] integerValue]) : (sd[@"ms"] ? MAX(1, [sd[@"ms"] integerValue]) : 10);
            NSString *tid = [sd[@"targetId"] isKindOfClass:NSString.class] ? sd[@"targetId"] : ([sd[@"tid"] isKindOfClass:NSString.class] ? sd[@"tid"] : p.targets.firstObject.tid);
            id rawT = sd[@"type"];
            ROGStepType st = ROGStepTypeTap;
            if ([rawT isKindOfClass:NSString.class]) {
                NSString *ts = [(NSString *)rawT uppercaseString];
                if ([ts isEqualToString:@"SLEEP"]) st = ROGStepTypeSleep;
                else if ([ts isEqualToString:@"DOWN"]) st = ROGStepTypeDown;
                else if ([ts isEqualToString:@"UP"]) st = ROGStepTypeUp;
                else st = ROGStepTypeTap;
            } else if ([rawT isKindOfClass:NSNumber.class]) {
                st = (ROGStepType)[rawT integerValue];
            }
            if (st == ROGStepTypeSleep) [p.steps addObject:[ROGMacroStep sleepMs:ms]];
            else if (st == ROGStepTypeDown) [p.steps addObject:[ROGMacroStep down:tid]];
            else if (st == ROGStepTypeUp) [p.steps addObject:[ROGMacroStep up:tid]];
            else [p.steps addObject:[ROGMacroStep tap:tid ms:ms]];
        }
    }
    if (p.steps.count == 0) [p.steps addObject:[ROGMacroStep tap:p.targets.firstObject.tid ms:50]];
    return p;
}

+ (NSString *)exportApkCodeForProfile:(ROGTriggerProfile *)p {
    NSDictionary *root = @{ @"v": @1, @"type": @"profile", @"profile": [p toAndroidApkDict] };
    NSData *json = [NSJSONSerialization dataWithJSONObject:root options:0 error:nil];
    NSData *gz = ROGGzipCompress(json);
    if (!gz) return [[NSString alloc] initWithData:json encoding:NSUTF8StringEncoding] ?: @"";
    return [@"ROG1:" stringByAppendingString:ROGBase64UrlEncode(gz)];
}

+ (NSString *)exportApkCodeForProfiles:(NSArray<ROGTriggerProfile *> *)profiles {
    NSMutableArray *arr = [NSMutableArray array];
    for (ROGTriggerProfile *p in profiles) [arr addObject:[p toAndroidApkDict]];
    NSDictionary *root = @{ @"v": @1, @"type": @"bundle", @"profiles": arr };
    NSData *json = [NSJSONSerialization dataWithJSONObject:root options:0 error:nil];
    NSData *gz = ROGGzipCompress(json);
    if (!gz) return [[NSString alloc] initWithData:json encoding:NSUTF8StringEncoding] ?: @"";
    return [@"ROG1:" stringByAppendingString:ROGBase64UrlEncode(gz)];
}

+ (NSArray<ROGTriggerProfile *> *)importFromText:(NSString *)raw error:(NSString **)outErr {
    NSString *trimmed = [raw ?: @"" stringByTrimmingCharactersInSet:NSCharacterSet.whitespaceAndNewlineCharacterSet];
    if (trimmed.length == 0) {
        if (outErr) *outErr = @"กรุณาวางโค้ด ROG1: หรือ JSON โปรไฟล์";
        return nil;
    }
    NSData *jsonData = nil;
    NSRange pref = [trimmed rangeOfString:@"ROG1:"];
    if (pref.location != NSNotFound) {
        NSString *b64 = [[trimmed substringFromIndex:NSMaxRange(pref)] componentsSeparatedByCharactersInSet:NSCharacterSet.whitespaceAndNewlineCharacterSet].count > 0
            ? [[[trimmed substringFromIndex:NSMaxRange(pref)] componentsSeparatedByCharactersInSet:NSCharacterSet.whitespaceAndNewlineCharacterSet] componentsJoinedByString:@""]
            : @"";
        NSData *comp = ROGBase64UrlDecode(b64);
        jsonData = comp ? ROGGzipDecompress(comp) : nil;
        if (!jsonData) {
            if (outErr) *outErr = @"โค้ด ROG1: ไม่สมบูรณ์หรือเสียหาย";
            return nil;
        }
    } else {
        jsonData = [trimmed dataUsingEncoding:NSUTF8StringEncoding];
    }
    id parsed = jsonData ? [NSJSONSerialization JSONObjectWithData:jsonData options:0 error:nil] : nil;
    NSMutableArray<ROGTriggerProfile *> *out = [NSMutableArray array];
    if ([parsed isKindOfClass:NSArray.class]) {
        for (id item in (NSArray *)parsed) {
            if ([item isKindOfClass:NSDictionary.class]) [out addObject:[self fromAndroidApkDict:item]];
        }
    } else if ([parsed isKindOfClass:NSDictionary.class]) {
        NSDictionary *obj = (NSDictionary *)parsed;
        if ([obj[@"profiles"] isKindOfClass:NSArray.class]) {
            for (id item in obj[@"profiles"]) {
                if ([item isKindOfClass:NSDictionary.class]) [out addObject:[self fromAndroidApkDict:item]];
            }
        } else if ([obj[@"profile"] isKindOfClass:NSDictionary.class]) {
            [out addObject:[self fromAndroidApkDict:obj[@"profile"]]];
        } else if (obj[@"steps"] || obj[@"targets"] || obj[@"name"]) {
            [out addObject:[self fromAndroidApkDict:obj]];
        }
    }
    if (out.count == 0) {
        if (outErr) *outErr = @"ไม่พบข้อมูลโปรไฟล์ที่ถูกต้อง";
        return nil;
    }
    return out;
}

+ (NSMutableArray<ROGTriggerProfile *> *)defaultProfiles {
    // 1. กล (1/5/35ms · Hold Repeat)
    ROGTriggerProfile *p1 = [[ROGTriggerProfile alloc] init];
    p1.pid = @"prof_ar"; p1.name = @"กล"; p1.badge = @"กล";
    p1.enabled = YES; p1.mode = ROGMacroModeHoldRepeat; p1.repeatGapMs = 5;
    p1.sizePt = 82.0; p1.alpha = 0.90; p1.buttonStyle = ROGButtonStyleRing;
    p1.triggerX = 0.42; p1.triggerY = 0.18; p1.colorHex = 0x8B5CF6;
    ROGTargetPoint *t1 = [[ROGTargetPoint alloc] init];
    t1.tid = @"p1"; t1.label = @"ยิง"; t1.colorHex = 0xF59E0B; t1.x = 0.855; t1.y = 0.614;
    [p1.targets addObject:t1];
    [p1.steps addObjectsFromArray:@[
        [ROGMacroStep tap:@"p1" ms:1], [ROGMacroStep sleepMs:5], [ROGMacroStep tap:@"p1" ms:35]
    ]];

    // 2. สไน (39/7/1/700ms · Hold Repeat)
    ROGTriggerProfile *p2 = [[ROGTriggerProfile alloc] init];
    p2.pid = @"prof_sni"; p2.name = @"สไน"; p2.badge = @"สไน";
    p2.enabled = YES; p2.mode = ROGMacroModeHoldRepeat; p2.repeatGapMs = 5;
    p2.sizePt = 82.0; p2.alpha = 0.90; p2.buttonStyle = ROGButtonStyleRing;
    p2.triggerX = 0.621; p2.triggerY = 0.20; p2.colorHex = 0xE11D48;
    ROGTargetPoint *s1 = [[ROGTargetPoint alloc] init]; s1.tid = @"p1"; s1.label = @"ยิง"; s1.colorHex = 0xF59E0B; s1.x = 0.855; s1.y = 0.614;
    ROGTargetPoint *s2 = [[ROGTargetPoint alloc] init]; s2.tid = @"p2"; s2.label = @"1"; s2.colorHex = 0x06B6D4; s2.x = 0.620; s2.y = 0.716;
    [p2.targets addObjectsFromArray:@[s1, s2]];
    [p2.steps addObjectsFromArray:@[
        [ROGMacroStep tap:@"p1" ms:39], [ROGMacroStep sleepMs:7],
        [ROGMacroStep down:@"p2"], [ROGMacroStep sleepMs:1], [ROGMacroStep up:@"p2"],
        [ROGMacroStep sleepMs:700]
    ]];

    // 3. ซอง (39/7/1/430ms · Hold Repeat)
    ROGTriggerProfile *p3 = [[ROGTriggerProfile alloc] init];
    p3.pid = @"prof_sg"; p3.name = @"ซอง"; p3.badge = @"ซอง";
    p3.enabled = YES; p3.mode = ROGMacroModeHoldRepeat; p3.repeatGapMs = 5;
    p3.sizePt = 82.0; p3.alpha = 0.90; p3.buttonStyle = ROGButtonStyleRing;
    p3.triggerX = 0.491; p3.triggerY = 0.20; p3.colorHex = 0x06B6D4;
    ROGTargetPoint *g1 = [[ROGTargetPoint alloc] init]; g1.tid = @"p1"; g1.label = @"ยิง"; g1.colorHex = 0xF59E0B; g1.x = 0.855; g1.y = 0.614;
    ROGTargetPoint *g2 = [[ROGTargetPoint alloc] init]; g2.tid = @"p2"; g2.label = @"1"; g2.colorHex = 0x06B6D4; g2.x = 0.620; g2.y = 0.716;
    [p3.targets addObjectsFromArray:@[g1, g2]];
    [p3.steps addObjectsFromArray:@[
        [ROGMacroStep tap:@"p1" ms:39], [ROGMacroStep sleepMs:7],
        [ROGMacroStep down:@"p2"], [ROGMacroStep sleepMs:1], [ROGMacroStep up:@"p2"],
        [ROGMacroStep sleepMs:430]
    ]];

    return [@[p1, p2, p3] mutableCopy];
}
@end

@implementation ROGMacroStore
static NSString *const kKeyProfiles = @"rog_ios_profiles_v2";
static NSString *const kKeyActiveId = @"rog_ios_active_pid";
static NSString *const kKeyHideRet = @"rog_ios_hide_reticles";
static NSString *const kKeyWolfAlpha = @"rog_ios_wolf_alpha";
static NSString *const kKeyCrosshair = @"rog_ios_crosshair_v1";

+ (NSMutableArray<ROGTriggerProfile *> *)loadProfiles {
    NSData *data = [[NSUserDefaults standardUserDefaults] dataForKey:kKeyProfiles];
    if (data) {
        NSArray *arr = [NSJSONSerialization JSONObjectWithData:data options:0 error:nil];
        if ([arr isKindOfClass:NSArray.class] && arr.count > 0) {
            NSMutableArray *out = [NSMutableArray array];
            for (NSDictionary *d in arr) {
                if ([d isKindOfClass:NSDictionary.class]) [out addObject:[ROGTriggerProfile fromDict:d]];
            }
            if (out.count > 0) return out;
        }
    }
    NSMutableArray *defs = [ROGTriggerProfile defaultProfiles];
    [self saveProfiles:defs];
    return defs;
}

+ (void)saveProfiles:(NSArray<ROGTriggerProfile *> *)profiles {
    NSMutableArray *arr = [NSMutableArray array];
    for (ROGTriggerProfile *p in profiles) [arr addObject:[p toDict]];
    NSData *data = [NSJSONSerialization dataWithJSONObject:arr options:0 error:nil];
    if (data) [[NSUserDefaults standardUserDefaults] setObject:data forKey:kKeyProfiles];
}

+ (NSString *)activeProfileId {
    return [[NSUserDefaults standardUserDefaults] stringForKey:kKeyActiveId] ?: @"prof_ar";
}
+ (void)setActiveProfileId:(NSString *)pid {
    [[NSUserDefaults standardUserDefaults] setObject:(pid ?: @"prof_ar") forKey:kKeyActiveId];
}
+ (BOOL)hideReticlesInPlay {
    return [[NSUserDefaults standardUserDefaults] boolForKey:kKeyHideRet];
}
+ (void)setHideReticlesInPlay:(BOOL)hide {
    [[NSUserDefaults standardUserDefaults] setBool:hide forKey:kKeyHideRet];
}
+ (CGFloat)wolfAlpha {
    NSNumber *v = [[NSUserDefaults standardUserDefaults] objectForKey:kKeyWolfAlpha];
    return v ? MAX(0.05, MIN(1.0, v.doubleValue)) : 0.92;
}
+ (void)setWolfAlpha:(CGFloat)alpha {
    [[NSUserDefaults standardUserDefaults] setDouble:MAX(0.05, MIN(1.0, alpha)) forKey:kKeyWolfAlpha];
}
+ (NSDictionary *)crosshairConfig {
    NSDictionary *def = @{
        @"enabled": @NO, @"style": @0, @"size": @18, @"thickness": @2,
        @"gap": @4, @"color": @(0x22C55E), @"alpha": @0.92
    };
    NSDictionary *saved = [[NSUserDefaults standardUserDefaults] dictionaryForKey:kKeyCrosshair];
    if (![saved isKindOfClass:NSDictionary.class]) return def;
    NSMutableDictionary *m = [def mutableCopy];
    [m addEntriesFromDictionary:saved];
    return m;
}
+ (void)setCrosshairConfig:(NSDictionary *)cfg {
    if (![cfg isKindOfClass:NSDictionary.class]) return;
    NSMutableDictionary *m = [[self crosshairConfig] mutableCopy];
    if (cfg[@"enabled"]) m[@"enabled"] = @([cfg[@"enabled"] boolValue]);
    if (cfg[@"style"]) m[@"style"] = @(MAX(0, MIN(4, [cfg[@"style"] integerValue])));
    if (cfg[@"size"]) m[@"size"] = @(MAX(8, MIN(48, [cfg[@"size"] integerValue])));
    if (cfg[@"thickness"]) m[@"thickness"] = @(MAX(1, MIN(5, [cfg[@"thickness"] integerValue])));
    if (cfg[@"gap"]) m[@"gap"] = @(MAX(0, MIN(14, [cfg[@"gap"] integerValue])));
    if (cfg[@"color"]) m[@"color"] = @((uint32_t)[cfg[@"color"] unsignedLongValue]);
    if (cfg[@"alpha"]) m[@"alpha"] = @(MAX(0.2, MIN(1.0, [cfg[@"alpha"] doubleValue])));
    [[NSUserDefaults standardUserDefaults] setObject:m forKey:kKeyCrosshair];
}
+ (UIColor *)colorFromHex:(uint32_t)hex alpha:(CGFloat)a {
    return [UIColor colorWithRed:((hex >> 16) & 0xFF) / 255.0
                           green:((hex >> 8) & 0xFF) / 255.0
                            blue:(hex & 0xFF) / 255.0
                           alpha:a];
}
@end

#import "ROGProfileModel.h"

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

+ (NSMutableArray<ROGTriggerProfile *> *)defaultProfiles {
    ROGTriggerProfile *p1 = [[ROGTriggerProfile alloc] init];
    p1.pid = @"prof_1590"; p1.name = @"ยิงคู่ 1/5/90"; p1.badge = @"ยิงคู่";
    p1.enabled = YES; p1.mode = ROGMacroModeHoldRepeat; p1.repeatGapMs = 5;
    p1.triggerX = 0.84; p1.triggerY = 0.22; p1.colorHex = 0xA855F7;
    ROGTargetPoint *t1 = [[ROGTargetPoint alloc] init];
    t1.tid = @"p1"; t1.label = @"ยิง"; t1.colorHex = 0xF59E0B; t1.x = 0.85; t1.y = 0.63;
    [p1.targets addObject:t1];
    [p1.steps addObjectsFromArray:@[
        [ROGMacroStep tap:@"p1" ms:1], [ROGMacroStep sleepMs:5], [ROGMacroStep tap:@"p1" ms:90]
    ]];

    ROGTriggerProfile *p2 = [[ROGTriggerProfile alloc] init];
    p2.pid = @"prof_qs31"; p2.name = @"สลับสไน 3-1"; p2.badge = @"สไน 3-1";
    p2.enabled = YES; p2.mode = ROGMacroModeHoldRepeat; p2.repeatGapMs = 5;
    p2.triggerX = 0.72; p2.triggerY = 0.22; p2.colorHex = 0xEC4899;
    ROGTargetPoint *s1 = [[ROGTargetPoint alloc] init]; s1.tid = @"p1"; s1.label = @"ยิง"; s1.colorHex = 0xF59E0B; s1.x = 0.85; s1.y = 0.63;
    ROGTargetPoint *s3 = [[ROGTargetPoint alloc] init]; s3.tid = @"p3"; s3.label = @"3"; s3.colorHex = 0xFF234D; s3.x = 0.62; s3.y = 0.75;
    ROGTargetPoint *s2 = [[ROGTargetPoint alloc] init]; s2.tid = @"p2"; s2.label = @"1"; s2.colorHex = 0x00D8FF; s2.x = 0.54; s2.y = 0.75;
    [p2.targets addObjectsFromArray:@[s1, s3, s2]];
    [p2.steps addObjectsFromArray:@[
        [ROGMacroStep tap:@"p1" ms:59], [ROGMacroStep sleepMs:5],
        [ROGMacroStep down:@"p3"], [ROGMacroStep sleepMs:17],
        [ROGMacroStep down:@"p2"], [ROGMacroStep sleepMs:1],
        [ROGMacroStep up:@"p3"], [ROGMacroStep sleepMs:175], [ROGMacroStep up:@"p2"]
    ]];
    return [@[p1, p2] mutableCopy];
}
@end

@implementation ROGMacroStore
static NSString *const kKeyProfiles = @"rog_ios_profiles_v1";
static NSString *const kKeyActiveId = @"rog_ios_active_pid";
static NSString *const kKeyHideRet = @"rog_ios_hide_reticles";
static NSString *const kKeyWolfAlpha = @"rog_ios_wolf_alpha";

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
    return [[NSUserDefaults standardUserDefaults] stringForKey:kKeyActiveId] ?: @"prof_1590";
}
+ (void)setActiveProfileId:(NSString *)pid {
    [[NSUserDefaults standardUserDefaults] setObject:(pid ?: @"prof_1590") forKey:kKeyActiveId];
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
+ (UIColor *)colorFromHex:(uint32_t)hex alpha:(CGFloat)a {
    return [UIColor colorWithRed:((hex >> 16) & 0xFF) / 255.0
                           green:((hex >> 8) & 0xFF) / 255.0
                            blue:(hex & 0xFF) / 255.0
                           alpha:a];
}
@end

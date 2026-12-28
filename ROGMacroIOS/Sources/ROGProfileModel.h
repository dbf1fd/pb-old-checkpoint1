#import <UIKit/UIKit.h>

NS_ASSUME_NONNULL_BEGIN

typedef NS_ENUM(NSInteger, ROGMacroMode) {
    ROGMacroModeHoldRepeat = 0,
    ROGMacroModeOnce = 1,
    ROGMacroModeToggleLoop = 2
};

typedef NS_ENUM(NSInteger, ROGStepType) {
    ROGStepTypeTap = 0,
    ROGStepTypeDown = 1,
    ROGStepTypeUp = 2,
    ROGStepTypeSleep = 3
};

typedef NS_ENUM(NSInteger, ROGButtonStyle) {
    ROGButtonStyleRing = 0,
    ROGButtonStyleGlass = 1,
    ROGButtonStyleHex = 2,
    ROGButtonStylePill = 3,
    ROGButtonStyleGhost = 4
};

@interface ROGTargetPoint : NSObject
@property (nonatomic, copy) NSString *tid;
@property (nonatomic, copy) NSString *label;
@property (nonatomic, assign) uint32_t colorHex;
@property (nonatomic, assign) CGFloat x; // 0..1
@property (nonatomic, assign) CGFloat y; // 0..1
- (NSDictionary *)toDict;
+ (instancetype)fromDict:(NSDictionary *)d;
@end

@interface ROGMacroStep : NSObject
@property (nonatomic, assign) ROGStepType type;
@property (nonatomic, copy, nullable) NSString *targetId;
@property (nonatomic, assign) NSInteger durationMs;
+ (instancetype)tap:(NSString *)targetId ms:(NSInteger)ms;
+ (instancetype)down:(NSString *)targetId;
+ (instancetype)up:(NSString *)targetId;
+ (instancetype)sleepMs:(NSInteger)ms;
- (NSDictionary *)toDict;
+ (instancetype)fromDict:(NSDictionary *)d;
@end

@interface ROGTriggerProfile : NSObject
@property (nonatomic, copy) NSString *pid;
@property (nonatomic, copy) NSString *name;
@property (nonatomic, copy) NSString *badge;
@property (nonatomic, assign) BOOL enabled;
@property (nonatomic, assign) ROGMacroMode mode;
@property (nonatomic, assign) NSInteger repeatGapMs;
@property (nonatomic, assign) CGFloat triggerX; // 0..1
@property (nonatomic, assign) CGFloat triggerY; // 0..1
@property (nonatomic, assign) CGFloat sizePt;   // 44..130
@property (nonatomic, assign) CGFloat alpha;    // 0.05..1.0
@property (nonatomic, assign) ROGButtonStyle buttonStyle;
@property (nonatomic, assign) uint32_t colorHex;
@property (nonatomic, strong) NSMutableArray<ROGTargetPoint *> *targets;
@property (nonatomic, strong) NSMutableArray<ROGMacroStep *> *steps;

- (NSInteger)totalDurationMs;
- (NSInteger)targetIndexForId:(nullable NSString *)tid;
- (ROGTargetPoint *)addNewTarget;
- (NSDictionary *)toDict;
- (NSDictionary *)toAndroidApkDict;
+ (instancetype)fromDict:(NSDictionary *)d;
+ (instancetype)fromAndroidApkDict:(NSDictionary *)d;
+ (NSString *)exportApkCodeForProfile:(ROGTriggerProfile *)p;
+ (NSString *)exportApkCodeForProfiles:(NSArray<ROGTriggerProfile *> *)profiles;
+ (nullable NSArray<ROGTriggerProfile *> *)importFromText:(NSString *)raw error:(NSString * _Nullable * _Nullable)outErr;
+ (NSMutableArray<ROGTriggerProfile *> *)profilesFromServerDefs:(NSArray<NSDictionary *> *)defs;
+ (NSMutableArray<ROGTriggerProfile *> *)defaultProfiles;
@end

@interface ROGMacroStore : NSObject
+ (NSMutableArray<ROGTriggerProfile *> *)loadProfiles;
+ (void)saveProfiles:(NSArray<ROGTriggerProfile *> *)profiles;
+ (NSString *)activeProfileId;
+ (void)setActiveProfileId:(NSString *)pid;
+ (BOOL)hideReticlesInPlay;
+ (void)setHideReticlesInPlay:(BOOL)hide;
+ (CGFloat)wolfAlpha;
+ (void)setWolfAlpha:(CGFloat)alpha;
+ (NSDictionary *)crosshairConfig;
+ (void)setCrosshairConfig:(NSDictionary *)cfg;
+ (NSDictionary *)fpsConfig;
+ (void)setFpsConfig:(NSDictionary *)cfg;
+ (UIColor *)colorFromHex:(uint32_t)hex alpha:(CGFloat)a;
@end

NS_ASSUME_NONNULL_END

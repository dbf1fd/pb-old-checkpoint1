#import "ROGMacroEngine.h"
#import "ROGTouchInjector.h"

@implementation ROGMacroEngine {
    dispatch_queue_t _workerQueue;
    NSUInteger _gen;
    NSString *_runningId;
}

+ (instancetype)shared {
    static ROGMacroEngine *inst;
    static dispatch_once_t onceToken;
    dispatch_once(&onceToken, ^{
        inst = [[ROGMacroEngine alloc] init];
    });
    return inst;
}

- (instancetype)init {
    self = [super init];
    if (self) {
        dispatch_queue_attr_t attr = dispatch_queue_attr_make_with_qos_class(
            DISPATCH_QUEUE_SERIAL, QOS_CLASS_USER_INTERACTIVE, 0);
        _workerQueue = dispatch_queue_create("com.yorur.rogmacro.engine", attr);
    }
    return self;
}

- (NSString *)runningProfileId {
    return _runningId;
}

- (void)notifyActive:(NSString *)pid {
    _runningId = pid;
    void (^cb)(NSString *) = self.onActiveChanged;
    if (cb) {
        dispatch_async(dispatch_get_main_queue(), ^{ cb(pid); });
    }
}

- (void)startProfile:(ROGTriggerProfile *)profile {
    if (!profile || profile.steps.count == 0 || profile.targets.count == 0) return;

    NSArray<ROGTargetPoint *> *targetsSnap = [profile.targets copy];
    NSArray<ROGMacroStep *> *stepsSnap = [profile.steps copy];
    BOOL loop = (profile.mode != ROGMacroModeOnce);
    NSInteger gapMs = MAX(1, profile.repeatGapMs);
    NSString *pid = [profile.pid copy];

    NSUInteger myGen;
    @synchronized (self) {
        _gen++;
        myGen = _gen;
    }
    [self notifyActive:pid];

    dispatch_async(_workerQueue, ^{
        ROGTouchInjector *inj = [ROGTouchInjector shared];
        while (YES) {
            if (![self isGenActive:myGen]) break;
            for (ROGMacroStep *s in stepsSnap) {
                if (![self isGenActive:myGen]) break;
                NSInteger idx = 0;
                if (s.targetId) {
                    for (NSInteger i = 0; i < (NSInteger)targetsSnap.count; i++) {
                        if ([targetsSnap[i].tid isEqualToString:s.targetId]) { idx = i; break; }
                    }
                }
                ROGTargetPoint *tp = targetsSnap[idx];
                CGPoint norm = CGPointMake(tp.x, tp.y);

                if (s.type == ROGStepTypeTap) {
                    [inj touchDownAtSlot:idx normalizedPoint:norm];
                    if (![self interruptibleSleepMs:MAX(1, s.durationMs) gen:myGen]) break;
                    [inj touchUpAtSlot:idx];
                } else if (s.type == ROGStepTypeDown) {
                    [inj touchDownAtSlot:idx normalizedPoint:norm];
                } else if (s.type == ROGStepTypeUp) {
                    [inj touchUpAtSlot:idx];
                } else if (s.type == ROGStepTypeSleep) {
                    if (![self interruptibleSleepMs:MAX(1, s.durationMs) gen:myGen]) break;
                }
            }
            [inj flushAllSlots];
            if (!loop || ![self isGenActive:myGen]) break;
            if (![self interruptibleSleepMs:gapMs gen:myGen]) break;
        }
        [inj flushAllSlots];
        if ([self isGenActive:myGen]) {
            @synchronized (self) {
                if (self->_gen == myGen) self->_gen++;
            }
            [self notifyActive:nil];
        }
    });
}

- (void)stopAll {
    @synchronized (self) {
        _gen++;
    }
    [[ROGTouchInjector shared] flushAllSlots];
    [self notifyActive:nil];
}

- (BOOL)isGenActive:(NSUInteger)gen {
    @synchronized (self) {
        return _gen == gen;
    }
}

- (BOOL)interruptibleSleepMs:(NSInteger)ms gen:(NSUInteger)gen {
    NSInteger remaining = ms;
    while (remaining > 0) {
        if (![self isGenActive:gen]) return NO;
        NSInteger slice = MIN(remaining, 8);
        usleep((useconds_t)(slice * 1000));
        remaining -= slice;
    }
    return [self isGenActive:gen];
}

@end

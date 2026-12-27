#import "ROGOverlayUI.h"
#import "ROGProfileModel.h"
#import "ROGMacroEngine.h"
#import "ROGWebGameViewController.h"

// Pass-through overlay UIWindow: ONLY intercepts touches on our own interactive views,
// leaving all game touches (left joystick, aiming, HUD) 100% untouched!
@interface ROGPassthroughWindow : UIWindow
@property (nonatomic, weak) UIView *overlayCanvas;
@end

@implementation ROGPassthroughWindow
- (UIView *)hitTest:(CGPoint)point withEvent:(UIEvent *)event {
    UIView *hit = [super hitTest:point withEvent:event];
    if (!hit || hit == self || hit == self.rootViewController.view || hit == self.overlayCanvas) {
        return nil;
    }
    return hit;
}
@end

typedef NS_ENUM(NSInteger, ROGEdge) {
    ROGEdgeTop = 0,
    ROGEdgeLeft = 1,
    ROGEdgeRight = 2
};

@implementation ROGOverlayUI {
    ROGPassthroughWindow *_win;
    UIView *_canvas;
    NSMutableArray<ROGTriggerProfile *> *_profiles;
    BOOL _visible;
    BOOL _editMode;
    BOOL _dockOpen;
    BOOL _studioOpen;
    NSInteger _activeTab; // 0=Macro, 1=Button & HUD
    ROGEdge _wolfEdge;

    UIButton *_wolfBtn;
    UIView *_dockView;
    UIView *_editPill;
    UIView *_studioPanel;
    UIScrollView *_railScroll;
    UIScrollView *_stageScroll;
    UIButton *_btnTabMacro;
    UIButton *_btnTabHud;

    NSMutableDictionary<NSString *, UIButton *> *_triggerBtns;
    NSMutableArray<UIView *> *_reticleViews;
    NSString *_runningPid;
}

+ (instancetype)shared {
    static ROGOverlayUI *inst;
    static dispatch_once_t onceToken;
    dispatch_once(&onceToken, ^{ inst = [[ROGOverlayUI alloc] init]; });
    return inst;
}

- (instancetype)init {
    self = [super init];
    if (self) {
        _profiles = [ROGMacroStore loadProfiles];
        _triggerBtns = [NSMutableDictionary dictionary];
        _reticleViews = [NSMutableArray array];
        _wolfEdge = ROGEdgeTop;
        __weak typeof(self) weakSelf = self;
        [ROGMacroEngine shared].onActiveChanged = ^(NSString *pid) {
            __strong typeof(weakSelf) s = weakSelf;
            if (!s) return;
            s->_runningPid = pid;
            [s refreshTriggerButtonStyles];
        };
    }
    return self;
}

- (ROGTriggerProfile *)activeProfile {
    NSString *aid = [ROGMacroStore activeProfileId];
    for (ROGTriggerProfile *p in _profiles) {
        if ([p.pid isEqualToString:aid]) return p;
    }
    return _profiles.firstObject;
}

- (void)show {
    if (_visible) return;
    _visible = YES;
    _profiles = [ROGMacroStore loadProfiles];

    UIWindowScene *scene = nil;
    if (@available(iOS 13.0, *)) {
        for (UIScene *s in UIApplication.sharedApplication.connectedScenes) {
            if ([s isKindOfClass:UIWindowScene.class]) { scene = (UIWindowScene *)s; break; }
        }
    }
    if (@available(iOS 13.0, *)) {
        _win = scene ? [[ROGPassthroughWindow alloc] initWithWindowScene:scene] : [[ROGPassthroughWindow alloc] initWithFrame:UIScreen.mainScreen.bounds];
    } else {
        _win = [[ROGPassthroughWindow alloc] initWithFrame:UIScreen.mainScreen.bounds];
    }
    _win.windowLevel = UIWindowLevelAlert + 10;
    _win.backgroundColor = UIColor.clearColor;

    UIViewController *vc = [[UIViewController alloc] init];
    vc.view.backgroundColor = UIColor.clearColor;
    _win.rootViewController = vc;

    _canvas = [[UIView alloc] initWithFrame:vc.view.bounds];
    _canvas.autoresizingMask = UIViewAutoresizingFlexibleWidth | UIViewAutoresizingFlexibleHeight;
    _canvas.backgroundColor = UIColor.clearColor;
    [vc.view addSubview:_canvas];
    _win.overlayCanvas = _canvas;
    _win.hidden = NO;

    [self buildWolfIcon];
    [self rebuildTriggersAndReticles];
}

- (void)hideAll {
    [[ROGMacroEngine shared] stopAll];
    _visible = NO;
    _editMode = NO;
    _dockOpen = NO;
    _studioOpen = NO;
    _win.hidden = YES;
    _win = nil;
    _canvas = nil;
    _wolfBtn = nil;
    _dockView = nil;
    _editPill = nil;
    _studioPanel = nil;
    [_triggerBtns removeAllObjects];
    [_reticleViews removeAllObjects];
}

#pragma mark - Cyber Wolf Edge-Peeking Icon

- (void)buildWolfIcon {
    _wolfBtn = [UIButton buttonWithType:UIButtonTypeCustom];
    _wolfBtn.frame = CGRectMake(_canvas.bounds.size.width * 0.25, 0, 68, 42);
    _wolfBtn.backgroundColor = [ROGMacroStore colorFromHex:0x141026 alpha:0.92];
    _wolfBtn.layer.borderWidth = 1.5;
    _wolfBtn.layer.borderColor = [ROGMacroStore colorFromHex:0xA855F7 alpha:0.9].CGColor;
    _wolfBtn.layer.cornerRadius = 12;
    _wolfBtn.layer.maskedCorners = kCALayerMinXMaxYCorner | kCALayerMaxXMaxYCorner;
    [_wolfBtn setTitle:@"ROG" forState:UIControlStateNormal];
    [_wolfBtn setTitleColor:[ROGMacroStore colorFromHex:0xE9D5FF alpha:1.0] forState:UIControlStateNormal];
    _wolfBtn.titleLabel.font = [UIFont boldSystemFontOfSize:12];
    _wolfBtn.alpha = [ROGMacroStore wolfAlpha];

    // Load optional Cyber Wolf sprite if bundled inside Frameworks/ROGMacroAssets/
    NSString *imgPath = [[NSBundle mainBundle] pathForResource:@"ic_wolf_top" ofType:@"png"];
    if (imgPath) {
        UIImage *img = [UIImage imageWithContentsOfFile:imgPath];
        if (img) {
            [_wolfBtn setImage:img forState:UIControlStateNormal];
            [_wolfBtn setTitle:@"" forState:UIControlStateNormal];
            _wolfBtn.imageView.contentMode = UIViewContentModeScaleAspectFit;
            _wolfBtn.backgroundColor = UIColor.clearColor;
            _wolfBtn.layer.borderWidth = 0;
        }
    }

    [_wolfBtn addTarget:self action:@selector(onWolfTap) forControlEvents:UIControlEventTouchUpInside];
    UIPanGestureRecognizer *pan = [[UIPanGestureRecognizer alloc] initWithTarget:self action:@selector(onWolfPan:)];
    [_wolfBtn addGestureRecognizer:pan];
    [_canvas addSubview:_wolfBtn];
}

- (void)onWolfTap {
    if (_editMode) {
        [self setEditMode:NO];
        return;
    }
    _dockOpen = !_dockOpen;
    if (_dockOpen) [self showDock];
    else { [_dockView removeFromSuperview]; _dockView = nil; }
}

- (void)onWolfPan:(UIPanGestureRecognizer *)g {
    CGPoint tr = [g translationInView:_canvas];
    if (g.state == UIGestureRecognizerStateBegan) {
        _dockOpen = NO;
        [_dockView removeFromSuperview]; _dockView = nil;
    } else if (g.state == UIGestureRecognizerStateChanged) {
        CGPoint c = _wolfBtn.center;
        c.x = MAX(24, MIN(_canvas.bounds.size.width - 24, c.x + tr.x));
        c.y = MAX(20, MIN(_canvas.bounds.size.height - 20, c.y + tr.y));
        _wolfBtn.center = c;
        [g setTranslation:CGPointZero inView:_canvas];
    } else if (g.state == UIGestureRecognizerStateEnded) {
        CGSize sz = _canvas.bounds.size;
        CGFloat dTop = _wolfBtn.center.y;
        CGFloat dLeft = _wolfBtn.center.x;
        CGFloat dRight = sz.width - _wolfBtn.center.x;
        CGRect target = _wolfBtn.frame;
        if (dTop < 90 && dTop <= dLeft && dTop <= dRight) {
            _wolfEdge = ROGEdgeTop;
            target = CGRectMake(MAX(16, MIN(sz.width - 84, _wolfBtn.frame.origin.x)), 0, 68, 42);
            _wolfBtn.layer.maskedCorners = kCALayerMinXMaxYCorner | kCALayerMaxXMaxYCorner;
            [self updateWolfImageForEdge:ROGEdgeTop];
        } else if (dLeft <= dRight) {
            _wolfEdge = ROGEdgeLeft;
            target = CGRectMake(0, MAX(16, MIN(sz.height - 84, _wolfBtn.frame.origin.y)), 42, 68);
            _wolfBtn.layer.maskedCorners = kCALayerMaxXMinYCorner | kCALayerMaxXMaxYCorner;
            [self updateWolfImageForEdge:ROGEdgeLeft];
        } else {
            _wolfEdge = ROGEdgeRight;
            target = CGRectMake(sz.width - 42, MAX(16, MIN(sz.height - 84, _wolfBtn.frame.origin.y)), 42, 68);
            _wolfBtn.layer.maskedCorners = kCALayerMinXMinYCorner | kCALayerMinXMaxYCorner;
            [self updateWolfImageForEdge:ROGEdgeRight];
        }
        [UIView animateWithDuration:0.18 animations:^{ self->_wolfBtn.frame = target; }];
    }
}

- (void)updateWolfImageForEdge:(ROGEdge)edge {
    NSString *name = (edge == ROGEdgeLeft) ? @"ic_wolf_left" : (edge == ROGEdgeRight ? @"ic_wolf_right" : @"ic_wolf_top");
    NSString *path = [[NSBundle mainBundle] pathForResource:name ofType:@"png"];
    if (!path) return;
    UIImage *img = [UIImage imageWithContentsOfFile:path];
    if (img) [_wolfBtn setImage:img forState:UIControlStateNormal];
}

- (void)showDock {
    [_dockView removeFromSuperview];
    CGFloat w = 296, h = 40;
    CGSize sz = _canvas.bounds.size;
    CGFloat x = MAX(8, MIN(sz.width - w - 8, CGRectGetMidX(_wolfBtn.frame) - w * 0.5));
    CGFloat y = (_wolfEdge == ROGEdgeTop) ? (CGRectGetMaxY(_wolfBtn.frame) + 6) : MAX(8, MIN(sz.height - h - 8, CGRectGetMidY(_wolfBtn.frame) - h * 0.5));
    if (_wolfEdge == ROGEdgeLeft) x = CGRectGetMaxX(_wolfBtn.frame) + 6;
    if (_wolfEdge == ROGEdgeRight) x = MAX(8, CGRectGetMinX(_wolfBtn.frame) - w - 6);

    _dockView = [[UIView alloc] initWithFrame:CGRectMake(x, y, w, h)];
    _dockView.backgroundColor = [ROGMacroStore colorFromHex:0x100D1E alpha:0.95];
    _dockView.layer.cornerRadius = 11;
    _dockView.layer.borderWidth = 1;
    _dockView.layer.borderColor = [ROGMacroStore colorFromHex:0xA855F7 alpha:0.75].CGColor;

    UIButton *bMove = [self pillBtn:@"ย้ายปุ่ม" frame:CGRectMake(6, 5, 68, 30) bg:0x3A2A10 border:0xF59E0B];
    [bMove addTarget:self action:@selector(onDockMove) forControlEvents:UIControlEventTouchUpInside];
    [_dockView addSubview:bMove];

    UIButton *bStudio = [self pillBtn:_studioOpen ? @"ปิดเมนู" : @"มาโคร" frame:CGRectMake(80, 5, 72, 30) bg:0x2B194C border:0xA855F7];
    [bStudio addTarget:self action:@selector(onDockStudio) forControlEvents:UIControlEventTouchUpInside];
    [_dockView addSubview:bStudio];

    UIButton *bGame = [self pillBtn:@"เว็บเกม" frame:CGRectMake(158, 5, 86, 30) bg:0x12324A border:0x38BDF8];
    [bGame addTarget:self action:@selector(onDockGameUrl) forControlEvents:UIControlEventTouchUpInside];
    [_dockView addSubview:bGame];

    UIButton *bClose = [self pillBtn:@"ซ่อน" frame:CGRectMake(250, 5, 40, 30) bg:0x45161B border:0xEF4444];
    [bClose addTarget:self action:@selector(onDockHideTriggers) forControlEvents:UIControlEventTouchUpInside];
    [_dockView addSubview:bClose];

    [_canvas addSubview:_dockView];
}

- (void)onDockGameUrl {
    _dockOpen = NO; [_dockView removeFromSuperview]; _dockView = nil;
    [[ROGWebGameViewController shared] presentGameUrlPicker];
}

- (void)onDockMove {
    _dockOpen = NO; [_dockView removeFromSuperview]; _dockView = nil;
    [self setEditMode:YES];
}

- (void)onDockStudio {
    _dockOpen = NO; [_dockView removeFromSuperview]; _dockView = nil;
    _studioOpen = !_studioOpen;
    if (_studioOpen) [self openStudioPanel];
    else { [_studioPanel removeFromSuperview]; _studioPanel = nil; }
}

- (void)onDockHideTriggers {
    _dockOpen = NO; [_dockView removeFromSuperview]; _dockView = nil;
    [[ROGMacroEngine shared] stopAll];
    for (UIButton *b in _triggerBtns.allValues) b.hidden = !b.hidden;
    for (UIView *r in _reticleViews) r.hidden = !r.hidden;
}

- (void)setEditMode:(BOOL)on {
    _editMode = on;
    if (on) {
        [[ROGMacroEngine shared] stopAll];
        _studioOpen = NO;
        [_studioPanel removeFromSuperview]; _studioPanel = nil;
        [self showEditPill];
    } else {
        [_editPill removeFromSuperview]; _editPill = nil;
        [ROGMacroStore saveProfiles:_profiles];
    }
    [self rebuildTriggersAndReticles];
}

- (void)showEditPill {
    [_editPill removeFromSuperview];
    CGFloat w = 290, h = 38;
    _editPill = [[UIView alloc] initWithFrame:CGRectMake((_canvas.bounds.size.width - w) * 0.5, 10, w, h)];
    _editPill.backgroundColor = [ROGMacroStore colorFromHex:0x100D1C alpha:0.95];
    _editPill.layer.cornerRadius = 19;
    _editPill.layer.borderWidth = 1.2;
    _editPill.layer.borderColor = [ROGMacroStore colorFromHex:0xFBBF24 alpha:1.0].CGColor;

    UILabel *lbl = [[UILabel alloc] initWithFrame:CGRectMake(14, 0, 178, h)];
    lbl.text = @"โหมดย้ายปุ่ม — ลากวางได้";
    lbl.textColor = [ROGMacroStore colorFromHex:0xFEF08A alpha:1.0];
    lbl.font = [UIFont boldSystemFontOfSize:11.5];
    [_editPill addSubview:lbl];

    UIButton *done = [UIButton buttonWithType:UIButtonTypeSystem];
    done.frame = CGRectMake(196, 5, 86, 28);
    [done setTitle:@"ล็อกตำแหน่ง" forState:UIControlStateNormal];
    [done setTitleColor:[ROGMacroStore colorFromHex:0x09070E alpha:1.0] forState:UIControlStateNormal];
    done.titleLabel.font = [UIFont boldSystemFontOfSize:11.5];
    done.backgroundColor = [ROGMacroStore colorFromHex:0xF59E0B alpha:1.0];
    done.layer.cornerRadius = 14;
    [done addTarget:self action:@selector(onEditDone) forControlEvents:UIControlEventTouchUpInside];
    [_editPill addSubview:done];
    [_canvas addSubview:_editPill];
}

- (void)onEditDone { [self setEditMode:NO]; }

#pragma mark - Floating Trigger Buttons & Target Reticles

- (void)rebuildTriggersAndReticles {
    for (UIButton *b in _triggerBtns.allValues) [b removeFromSuperview];
    [_triggerBtns removeAllObjects];
    for (UIView *v in _reticleViews) [v removeFromSuperview];
    [_reticleViews removeAllObjects];
    if (!_canvas) return;

    CGSize sz = _canvas.bounds.size;
    BOOL hideRet = [ROGMacroStore hideReticlesInPlay];
    NSArray<ROGTriggerProfile *> *list = _editMode ? @[ [self activeProfile] ] : _profiles;

    for (ROGTriggerProfile *p in list) {
        if (!_editMode && !p.enabled) continue;

        if (_editMode || !hideRet) {
            for (ROGTargetPoint *tp in p.targets) {
                CGFloat rSz = _editMode ? 48 : 38;
                UIView *ret = [[UIView alloc] initWithFrame:CGRectMake(tp.x * sz.width - rSz * 0.5, tp.y * sz.height - rSz * 0.5, rSz, rSz)];
                ret.backgroundColor = [ROGMacroStore colorFromHex:0x090710 alpha:0.65];
                ret.layer.cornerRadius = rSz * 0.5;
                ret.layer.borderWidth = _editMode ? 2.0 : 1.5;
                ret.layer.borderColor = [ROGMacroStore colorFromHex:tp.colorHex alpha:0.95].CGColor;
                ret.userInteractionEnabled = _editMode;

                UILabel *rl = [[UILabel alloc] initWithFrame:ret.bounds];
                rl.text = tp.label;
                rl.textColor = UIColor.whiteColor;
                rl.font = [UIFont boldSystemFontOfSize:11];
                rl.textAlignment = NSTextAlignmentCenter;
                [ret addSubview:rl];

                if (_editMode) {
                    UIPanGestureRecognizer *rp = [[UIPanGestureRecognizer alloc] initWithTarget:self action:@selector(onReticlePan:)];
                    ret.tag = (NSInteger)[p.targets indexOfObject:tp];
                    [ret addGestureRecognizer:rp];
                }
                [_canvas addSubview:ret];
                [_reticleViews addObject:ret];
            }
        }

        CGFloat w = (p.buttonStyle == ROGButtonStylePill) ? (p.sizePt * 1.38) : p.sizePt;
        CGFloat h = (p.buttonStyle == ROGButtonStylePill) ? (p.sizePt * 0.66) : p.sizePt;
        UIButton *btn = [UIButton buttonWithType:UIButtonTypeCustom];
        btn.frame = CGRectMake(p.triggerX * sz.width - w * 0.5, p.triggerY * sz.height - h * 0.5, w, h);
        btn.titleLabel.numberOfLines = 2;
        btn.titleLabel.textAlignment = NSTextAlignmentCenter;
        btn.accessibilityIdentifier = p.pid;

        if (_editMode) {
            UIPanGestureRecognizer *bp = [[UIPanGestureRecognizer alloc] initWithTarget:self action:@selector(onTriggerPan:)];
            [btn addGestureRecognizer:bp];
        } else {
            [btn addTarget:self action:@selector(onTriggerDown:) forControlEvents:UIControlEventTouchDown];
            [btn addTarget:self action:@selector(onTriggerUp:) forControlEvents:UIControlEventTouchUpInside | UIControlEventTouchUpOutside | UIControlEventTouchCancel];
        }

        _triggerBtns[p.pid] = btn;
        [_canvas addSubview:btn];
    }
    [self refreshTriggerButtonStyles];
    if (_wolfBtn) [_canvas bringSubviewToFront:_wolfBtn];
    if (_dockView) [_canvas bringSubviewToFront:_dockView];
    if (_editPill) [_canvas bringSubviewToFront:_editPill];
    if (_studioPanel) [_canvas bringSubviewToFront:_studioPanel];
}

- (void)refreshTriggerButtonStyles {
    for (ROGTriggerProfile *p in _profiles) {
        UIButton *btn = _triggerBtns[p.pid];
        if (!btn) continue;
        BOOL isRun = [p.pid isEqualToString:_runningPid];
        btn.alpha = p.alpha;
        UIColor *accent = [ROGMacroStore colorFromHex:p.colorHex alpha:1.0];

        if (_editMode) {
            btn.backgroundColor = [ROGMacroStore colorFromHex:0x2B200A alpha:0.85];
            btn.layer.borderColor = [ROGMacroStore colorFromHex:0xFDE047 alpha:1.0].CGColor;
            btn.layer.borderWidth = 2.0;
            [btn setTitle:[NSString stringWithFormat:@"ย้าย\n%@", p.badge] forState:UIControlStateNormal];
        } else {
            CGFloat fillA = (p.buttonStyle == ROGButtonStyleGhost) ? 0.14 : (p.buttonStyle == ROGButtonStyleGlass ? 0.35 : 0.78);
            btn.backgroundColor = isRun ? [ROGMacroStore colorFromHex:0xEC4899 alpha:0.88] : [ROGMacroStore colorFromHex:0x100D1E alpha:fillA];
            btn.layer.borderColor = (isRun ? UIColor.whiteColor : accent).CGColor;
            btn.layer.borderWidth = (p.buttonStyle == ROGButtonStyleGhost) ? 1.4 : 2.2;
            NSString *sub = (p.mode == ROGMacroModeOnce) ? @"1 ครั้ง" : (p.mode == ROGMacroModeToggleLoop ? @"เริ่มวน" : @"กดค้าง");
            [btn setTitle:isRun ? @"หยุด" : [NSString stringWithFormat:@"%@\n%@", p.badge, sub] forState:UIControlStateNormal];
        }
        btn.layer.cornerRadius = (p.buttonStyle == ROGButtonStyleHex) ? 14 : (p.buttonStyle == ROGButtonStylePill ? btn.bounds.size.height * 0.5 : btn.bounds.size.width * 0.5);
        btn.titleLabel.font = [UIFont boldSystemFontOfSize:MAX(10, MIN(14, p.sizePt * 0.16))];
        [btn setTitleColor:UIColor.whiteColor forState:UIControlStateNormal];
    }
}

- (ROGTriggerProfile *)profileForId:(NSString *)pid {
    for (ROGTriggerProfile *p in _profiles) if ([p.pid isEqualToString:pid]) return p;
    return nil;
}

- (void)onTriggerDown:(UIButton *)sender {
    ROGTriggerProfile *p = [self profileForId:sender.accessibilityIdentifier];
    if (!p) return;
    [UIView animateWithDuration:0.06 animations:^{ sender.transform = CGAffineTransformMakeScale(0.92, 0.92); }];
    if (p.mode == ROGMacroModeToggleLoop && [p.pid isEqualToString:_runningPid]) {
        [[ROGMacroEngine shared] stopAll];
        return;
    }
    [[ROGMacroEngine shared] startProfile:p];
}

- (void)onTriggerUp:(UIButton *)sender {
    [UIView animateWithDuration:0.07 animations:^{ sender.transform = CGAffineTransformIdentity; }];
    ROGTriggerProfile *p = [self profileForId:sender.accessibilityIdentifier];
    if (p && p.mode == ROGMacroModeHoldRepeat) {
        [[ROGMacroEngine shared] stopAll];
    }
}

- (void)onTriggerPan:(UIPanGestureRecognizer *)g {
    UIView *v = g.view;
    CGPoint tr = [g translationInView:_canvas];
    CGSize sz = _canvas.bounds.size;
    CGPoint c = CGPointMake(MAX(24, MIN(sz.width - 24, v.center.x + tr.x)), MAX(24, MIN(sz.height - 24, v.center.y + tr.y)));
    v.center = c;
    [g setTranslation:CGPointZero inView:_canvas];
    ROGTriggerProfile *p = [self activeProfile];
    p.triggerX = c.x / MAX(1.0, sz.width);
    p.triggerY = c.y / MAX(1.0, sz.height);
}

- (void)onReticlePan:(UIPanGestureRecognizer *)g {
    UIView *v = g.view;
    CGPoint tr = [g translationInView:_canvas];
    CGSize sz = _canvas.bounds.size;
    CGPoint c = CGPointMake(MAX(16, MIN(sz.width - 16, v.center.x + tr.x)), MAX(16, MIN(sz.height - 16, v.center.y + tr.y)));
    v.center = c;
    [g setTranslation:CGPointZero inView:_canvas];
    ROGTriggerProfile *p = [self activeProfile];
    if (v.tag >= 0 && v.tag < (NSInteger)p.targets.count) {
        p.targets[v.tag].x = c.x / MAX(1.0, sz.width);
        p.targets[v.tag].y = c.y / MAX(1.0, sz.height);
    }
}

#pragma mark - 2-Column ROG x G HUB Studio Panel

- (void)openStudioPanel {
    if (_studioPanel) { [self refreshStudio]; return; }
    CGSize sz = _canvas.bounds.size;
    CGFloat w = MIN(560, sz.width - 24), h = MIN(310, sz.height - 28);
    _studioPanel = [[UIView alloc] initWithFrame:CGRectMake((sz.width - w) * 0.5, (sz.height - h) * 0.5, w, h)];
    _studioPanel.backgroundColor = [ROGMacroStore colorFromHex:0x0E0B1A alpha:0.96];
    _studioPanel.layer.cornerRadius = 14;
    _studioPanel.layer.borderWidth = 1.4;
    _studioPanel.layer.borderColor = [ROGMacroStore colorFromHex:0xA855F7 alpha:0.8].CGColor;
    _studioPanel.clipsToBounds = YES;

    // Header (draggable)
    UIView *hdr = [[UIView alloc] initWithFrame:CGRectMake(0, 0, w, 40)];
    hdr.backgroundColor = [ROGMacroStore colorFromHex:0x17112B alpha:1.0];
    UIPanGestureRecognizer *hp = [[UIPanGestureRecognizer alloc] initWithTarget:self action:@selector(onStudioPan:)];
    [hdr addGestureRecognizer:hp];
    [_studioPanel addSubview:hdr];

    UILabel *brand = [[UILabel alloc] initWithFrame:CGRectMake(12, 0, 175, 40)];
    brand.text = @"YORUR5R5 · iOS MACRO";
    brand.textColor = [ROGMacroStore colorFromHex:0xE9D5FF alpha:1.0];
    brand.font = [UIFont boldSystemFontOfSize:12];
    [hdr addSubview:brand];

    _btnTabMacro = [self pillBtn:@"มาโคร" frame:CGRectMake(w - 220, 6, 78, 28) bg:0x4B217D border:0xA855F7];
    [_btnTabMacro addTarget:self action:@selector(onTabMacro) forControlEvents:UIControlEventTouchUpInside];
    [hdr addSubview:_btnTabMacro];

    _btnTabHud = [self pillBtn:@"ปุ่ม & HUD" frame:CGRectMake(w - 136, 6, 86, 28) bg:0x1A1530 border:0x2D2548];
    [_btnTabHud addTarget:self action:@selector(onTabHud) forControlEvents:UIControlEventTouchUpInside];
    [hdr addSubview:_btnTabHud];

    UIButton *bX = [self pillBtn:@"×" frame:CGRectMake(w - 42, 6, 32, 28) bg:0x45161B border:0xEF4444];
    [bX addTarget:self action:@selector(onCloseStudio) forControlEvents:UIControlEventTouchUpInside];
    [hdr addSubview:bX];

    // Left Profile Rail
    CGFloat railW = 148;
    _railScroll = [[UIScrollView alloc] initWithFrame:CGRectMake(8, 46, railW, h - 54)];
    _railScroll.backgroundColor = [ROGMacroStore colorFromHex:0x07060C alpha:0.9];
    _railScroll.layer.cornerRadius = 9;
    [_studioPanel addSubview:_railScroll];

    // Right Stage
    _stageScroll = [[UIScrollView alloc] initWithFrame:CGRectMake(railW + 16, 46, w - railW - 24, h - 54)];
    [_studioPanel addSubview:_stageScroll];

    [_canvas addSubview:_studioPanel];
    [self refreshStudio];
}

- (void)onStudioPan:(UIPanGestureRecognizer *)g {
    CGPoint tr = [g translationInView:_canvas];
    CGPoint c = _studioPanel.center;
    c.x = MAX(80, MIN(_canvas.bounds.size.width - 80, c.x + tr.x));
    c.y = MAX(60, MIN(_canvas.bounds.size.height - 60, c.y + tr.y));
    _studioPanel.center = c;
    [g setTranslation:CGPointZero inView:_canvas];
}

- (void)onTabMacro { _activeTab = 0; [self refreshStudio]; }
- (void)onTabHud { _activeTab = 1; [self refreshStudio]; }
- (void)onCloseStudio { _studioOpen = NO; [_studioPanel removeFromSuperview]; _studioPanel = nil; }

- (void)refreshStudio {
    if (!_studioPanel) return;
    ROGTriggerProfile *cur = [self activeProfile];
    _btnTabMacro.backgroundColor = [ROGMacroStore colorFromHex:(_activeTab == 0 ? 0x5B21B6 : 0x1A1530) alpha:1.0];
    _btnTabHud.backgroundColor = [ROGMacroStore colorFromHex:(_activeTab == 1 ? 0x9D174D : 0x1A1530) alpha:1.0];

    // Render Profile Rail
    for (UIView *v in _railScroll.subviews) [v removeFromSuperview];
    CGFloat ry = 6;
    for (NSInteger i = 0; i < (NSInteger)_profiles.count; i++) {
        ROGTriggerProfile *p = _profiles[i];
        BOOL sel = [p.pid isEqualToString:cur.pid];
        UIView *row = [[UIView alloc] initWithFrame:CGRectMake(6, ry, _railScroll.bounds.size.width - 12, 36)];
        row.backgroundColor = [ROGMacroStore colorFromHex:(sel ? 0x2E1A4D : 0x121020) alpha:1.0];
        row.layer.cornerRadius = 8;
        row.layer.borderWidth = 1;
        row.layer.borderColor = [ROGMacroStore colorFromHex:(sel ? 0xA855F7 : 0x251F3D) alpha:1.0].CGColor;

        UIButton *selBtn = [UIButton buttonWithType:UIButtonTypeCustom];
        selBtn.frame = CGRectMake(6, 0, row.bounds.size.width - 42, 36);
        selBtn.contentHorizontalAlignment = UIControlContentHorizontalAlignmentLeft;
        [selBtn setTitle:p.name forState:UIControlStateNormal];
        [selBtn setTitleColor:UIColor.whiteColor forState:UIControlStateNormal];
        selBtn.titleLabel.font = [UIFont boldSystemFontOfSize:11];
        selBtn.tag = i;
        [selBtn addTarget:self action:@selector(onPickProfile:) forControlEvents:UIControlEventTouchUpInside];
        [row addSubview:selBtn];

        UIButton *onBtn = [self pillBtn:(p.enabled ? @"ON" : @"OFF") frame:CGRectMake(row.bounds.size.width - 36, 7, 32, 22)
                                     bg:(p.enabled ? 0x14532D : 0x1E293B) border:(p.enabled ? 0x22C55E : 0x475569)];
        onBtn.tag = i;
        [onBtn addTarget:self action:@selector(onToggleProfileOn:) forControlEvents:UIControlEventTouchUpInside];
        [row addSubview:onBtn];

        [_railScroll addSubview:row];
        ry += 42;
    }
    UIButton *bAdd = [self pillBtn:@"+ สร้างโปรไฟล์" frame:CGRectMake(6, ry + 2, _railScroll.bounds.size.width - 12, 28) bg:0x14532D border:0x22C55E];
    [bAdd addTarget:self action:@selector(onAddProfile) forControlEvents:UIControlEventTouchUpInside];
    [_railScroll addSubview:bAdd];
    _railScroll.contentSize = CGSizeMake(_railScroll.bounds.size.width, ry + 38);

    // Render Right Stage
    for (UIView *v in _stageScroll.subviews) [v removeFromSuperview];
    CGFloat sw = _stageScroll.bounds.size.width;
    CGFloat sy = 4;

    if (_activeTab == 0) {
        // Mode buttons
        NSArray *modes = @[@"กดค้าง (HOLD)", @"1 ครั้ง", @"วนลูป (LOOP)"];
        CGFloat mw = (sw - 12) / 3.0;
        for (NSInteger m = 0; m < 3; m++) {
            BOOL on = (cur.mode == m);
            UIButton *mb = [self pillBtn:modes[m] frame:CGRectMake(m * (mw + 6), sy, mw, 28)
                                      bg:(on ? 0x7C3AED : 0x121020) border:(on ? 0xEC4899 : 0x2D2548)];
            mb.tag = m;
            [mb addTarget:self action:@selector(onPickMode:) forControlEvents:UIControlEventTouchUpInside];
            [_stageScroll addSubview:mb];
        }
        sy += 36;

        // Steps list (tap ms to edit, x to delete)
        UILabel *tl = [[UILabel alloc] initWithFrame:CGRectMake(0, sy, sw, 18)];
        tl.text = [NSString stringWithFormat:@"ไทม์ไลน์ (รวม %ld ms · แตะปุ่มตัวเลขเพื่อแก้ ms):", (long)[cur totalDurationMs]];
        tl.textColor = [ROGMacroStore colorFromHex:0xC4B5FD alpha:1.0];
        tl.font = [UIFont boldSystemFontOfSize:11];
        [_stageScroll addSubview:tl];
        sy += 22;

        CGFloat cx = 0;
        for (NSInteger i = 0; i < (NSInteger)cur.steps.count; i++) {
            ROGMacroStep *s = cur.steps[i];
            NSString *txt = (s.type == ROGStepTypeSleep) ? [NSString stringWithFormat:@"พัก %ldms", (long)s.durationMs]
                : (s.type == ROGStepTypeDown) ? [NSString stringWithFormat:@"▼%@", cur.targets[[cur targetIndexForId:s.targetId]].label]
                : (s.type == ROGStepTypeUp) ? [NSString stringWithFormat:@"▲%@", cur.targets[[cur targetIndexForId:s.targetId]].label]
                : [NSString stringWithFormat:@"คลิก[%@] %ldms", cur.targets[[cur targetIndexForId:s.targetId]].label, (long)s.durationMs];
            CGFloat bw = 88;
            if (cx + bw > sw) { cx = 0; sy += 34; }
            UIButton *sb = [self pillBtn:txt frame:CGRectMake(cx, sy, bw, 28) bg:0x17122B border:0xA855F7];
            sb.tag = i;
            [sb addTarget:self action:@selector(onTapStep:) forControlEvents:UIControlEventTouchUpInside];
            [_stageScroll addSubview:sb];
            cx += bw + 6;
        }
        sy += 38;

        // Add step / target buttons
        UIButton *bTap = [self pillBtn:@"+ คลิก" frame:CGRectMake(0, sy, 68, 28) bg:0x14532D border:0x22C55E];
        [bTap addTarget:self action:@selector(onAddTapStep) forControlEvents:UIControlEventTouchUpInside];
        [_stageScroll addSubview:bTap];

        UIButton *bSlp = [self pillBtn:@"+ พัก ms" frame:CGRectMake(74, sy, 74, 28) bg:0x1E293B border:0x38BDF8];
        [bSlp addTarget:self action:@selector(onAddSleepStep) forControlEvents:UIControlEventTouchUpInside];
        [_stageScroll addSubview:bSlp];

        if (cur.targets.count < 4) {
            UIButton *bTgt = [self pillBtn:@"+ จุดคลิก" frame:CGRectMake(154, sy, 78, 28) bg:0x2B194C border:0xA855F7];
            [bTgt addTarget:self action:@selector(onAddTarget) forControlEvents:UIControlEventTouchUpInside];
            [_stageScroll addSubview:bTgt];
        }
        sy += 38;
    } else {
        // Tab 1: Button Size, Button Opacity, Wolf Opacity, 5 Button Styles, Hide Reticles
        sy = [self addSliderRow:@"ขนาดปุ่ม" min:44 max:130 val:cur.sizePt y:sy width:sw action:@selector(onSizeChanged:)];
        sy = [self addSliderRow:@"ความทึบปุ่ม" min:0.05 max:1.0 val:cur.alpha y:sy width:sw action:@selector(onBtnAlphaChanged:)];
        sy = [self addSliderRow:@"ความทึบหมาป่า" min:0.05 max:1.0 val:[ROGMacroStore wolfAlpha] y:sy width:sw action:@selector(onWolfAlphaChanged:)];

        NSArray *styles = @[@"วงแหวน", @"กระจก", @"Hex", @"แคปซูล", @"โปร่งใส"];
        CGFloat stW = (sw - 16) / 5.0;
        for (NSInteger i = 0; i < 5; i++) {
            BOOL sel = (cur.buttonStyle == i);
            UIButton *sb = [self pillBtn:styles[i] frame:CGRectMake(i * (stW + 4), sy, stW, 26)
                                      bg:(sel ? 0x6D28D9 : 0x121020) border:(sel ? 0xA855F7 : 0x2D2548)];
            sb.tag = i;
            [sb addTarget:self action:@selector(onPickStyle:) forControlEvents:UIControlEventTouchUpInside];
            [_stageScroll addSubview:sb];
        }
        sy += 34;

        UIButton *bHide = [self pillBtn:([ROGMacroStore hideReticlesInPlay] ? @"เป้าจุดคลิก: ซ่อนอยู่" : @"เป้าจุดคลิก: แสดงอยู่")
                                  frame:CGRectMake(0, sy, 156, 28) bg:0x1A1530 border:0xA855F7];
        [bHide addTarget:self action:@selector(onToggleHideReticles) forControlEvents:UIControlEventTouchUpInside];
        [_stageScroll addSubview:bHide];

        UIButton *bReset = [self pillBtn:@"คืนค่าเริ่มต้น" frame:CGRectMake(164, sy, 108, 28) bg:0x45161B border:0xEF4444];
        [bReset addTarget:self action:@selector(onResetDefaults) forControlEvents:UIControlEventTouchUpInside];
        [_stageScroll addSubview:bReset];
        sy += 36;
    }
    _stageScroll.contentSize = CGSizeMake(sw, sy + 10);
}

- (CGFloat)addSliderRow:(NSString *)title min:(float)mn max:(float)mx val:(float)val y:(CGFloat)y width:(CGFloat)w action:(SEL)sel {
    UILabel *l = [[UILabel alloc] initWithFrame:CGRectMake(0, y, w, 16)];
    l.text = (mx <= 1.01) ? [NSString stringWithFormat:@"%@: %d%%", title, (int)roundf(val * 100)]
                          : [NSString stringWithFormat:@"%@: %d pt", title, (int)roundf(val)];
    l.textColor = [ROGMacroStore colorFromHex:0xE2E8F0 alpha:1.0];
    l.font = [UIFont boldSystemFontOfSize:11];
    [_stageScroll addSubview:l];

    UISlider *sl = [[UISlider alloc] initWithFrame:CGRectMake(0, y + 16, w, 28)];
    sl.minimumValue = mn; sl.maximumValue = mx; sl.value = val;
    sl.minimumTrackTintColor = [ROGMacroStore colorFromHex:0xA855F7 alpha:1.0];
    [sl addTarget:self action:sel forControlEvents:UIControlEventValueChanged];
    [_stageScroll addSubview:sl];
    return y + 48;
}

- (UIButton *)pillBtn:(NSString *)title frame:(CGRect)f bg:(uint32_t)bg border:(uint32_t)bd {
    UIButton *b = [UIButton buttonWithType:UIButtonTypeSystem];
    b.frame = f;
    [b setTitle:title forState:UIControlStateNormal];
    [b setTitleColor:UIColor.whiteColor forState:UIControlStateNormal];
    b.titleLabel.font = [UIFont boldSystemFontOfSize:10.5];
    b.backgroundColor = [ROGMacroStore colorFromHex:bg alpha:1.0];
    b.layer.cornerRadius = 7;
    b.layer.borderWidth = 1;
    b.layer.borderColor = [ROGMacroStore colorFromHex:bd alpha:0.9].CGColor;
    return b;
}

- (void)onPickProfile:(UIButton *)s {
    if (s.tag < (NSInteger)_profiles.count) {
        [ROGMacroStore setActiveProfileId:_profiles[s.tag].pid];
        [self refreshStudio];
    }
}
- (void)onToggleProfileOn:(UIButton *)s {
    if (s.tag < (NSInteger)_profiles.count) {
        _profiles[s.tag].enabled = !_profiles[s.tag].enabled;
        [ROGMacroStore saveProfiles:_profiles];
        [self rebuildTriggersAndReticles];
        [self refreshStudio];
    }
}
- (void)onAddProfile {
    ROGTriggerProfile *np = [[ROGTriggerProfile alloc] init];
    np.pid = [NSString stringWithFormat:@"prof_%ld", (long)NSDate.date.timeIntervalSince1970];
    np.name = [NSString stringWithFormat:@"โปรไฟล์ #%lu", (unsigned long)(_profiles.count + 1)];
    np.badge = [NSString stringWithFormat:@"ปุ่ม %lu", (unsigned long)(_profiles.count + 1)];
    np.triggerX = 0.62; np.triggerY = 0.25;
    ROGTargetPoint *tp = [[ROGTargetPoint alloc] init];
    tp.tid = @"p1"; tp.label = @"ยิง"; tp.colorHex = 0xF59E0B; tp.x = 0.85; tp.y = 0.63;
    [np.targets addObject:tp];
    [np.steps addObjectsFromArray:@[[ROGMacroStep tap:@"p1" ms:40], [ROGMacroStep sleepMs:15]]];
    [_profiles addObject:np];
    [ROGMacroStore setActiveProfileId:np.pid];
    [ROGMacroStore saveProfiles:_profiles];
    [self rebuildTriggersAndReticles];
    [self refreshStudio];
}
- (void)onPickMode:(UIButton *)s {
    [self activeProfile].mode = (ROGMacroMode)s.tag;
    [ROGMacroStore saveProfiles:_profiles];
    [self refreshTriggerButtonStyles];
    [self refreshStudio];
}
- (void)onTapStep:(UIButton *)s {
    ROGTriggerProfile *p = [self activeProfile];
    if (s.tag >= (NSInteger)p.steps.count) return;
    ROGMacroStep *st = p.steps[s.tag];
    UIAlertController *ac = [UIAlertController alertControllerWithTitle:@"แก้ไขขั้นตอน (ms)" message:nil preferredStyle:UIAlertControllerStyleAlert];
    [ac addTextFieldWithConfigurationHandler:^(UITextField *tf) {
        tf.keyboardType = UIKeyboardTypeNumberPad;
        tf.text = [NSString stringWithFormat:@"%ld", (long)st.durationMs];
    }];
    [ac addAction:[UIAlertAction actionWithTitle:@"บันทึก" style:UIAlertActionStyleDefault handler:^(UIAlertAction *a) {
        NSInteger v = MAX(1, MIN(10000, [ac.textFields.firstObject.text integerValue]));
        st.durationMs = v;
        [ROGMacroStore saveProfiles:self->_profiles];
        [self refreshStudio];
    }]];
    if (p.steps.count > 1) {
        [ac addAction:[UIAlertAction actionWithTitle:@"ลบชิ้นนี้" style:UIAlertActionStyleDestructive handler:^(UIAlertAction *a) {
            [p.steps removeObjectAtIndex:s.tag];
            [ROGMacroStore saveProfiles:self->_profiles];
            [self refreshStudio];
        }]];
    }
    [ac addAction:[UIAlertAction actionWithTitle:@"ยกเลิก" style:UIAlertActionStyleCancel handler:nil]];
    [_win.rootViewController presentViewController:ac animated:YES completion:nil];
}
- (void)onAddTapStep {
    ROGTriggerProfile *p = [self activeProfile];
    [p.steps addObject:[ROGMacroStep tap:p.targets.firstObject.tid ms:30]];
    [ROGMacroStore saveProfiles:_profiles];
    [self refreshStudio];
}
- (void)onAddSleepStep {
    [[self activeProfile].steps addObject:[ROGMacroStep sleepMs:10]];
    [ROGMacroStore saveProfiles:_profiles];
    [self refreshStudio];
}
- (void)onAddTarget {
    [[self activeProfile] addNewTarget];
    [ROGMacroStore saveProfiles:_profiles];
    [self rebuildTriggersAndReticles];
    [self refreshStudio];
}
- (void)onSizeChanged:(UISlider *)s {
    [self activeProfile].sizePt = s.value;
    [ROGMacroStore saveProfiles:_profiles];
    [self rebuildTriggersAndReticles];
}
- (void)onBtnAlphaChanged:(UISlider *)s {
    [self activeProfile].alpha = s.value;
    [ROGMacroStore saveProfiles:_profiles];
    [self refreshTriggerButtonStyles];
}
- (void)onWolfAlphaChanged:(UISlider *)s {
    [ROGMacroStore setWolfAlpha:s.value];
    _wolfBtn.alpha = s.value;
}
- (void)onPickStyle:(UIButton *)s {
    [self activeProfile].buttonStyle = (ROGButtonStyle)s.tag;
    [ROGMacroStore saveProfiles:_profiles];
    [self rebuildTriggersAndReticles];
    [self refreshStudio];
}
- (void)onToggleHideReticles {
    [ROGMacroStore setHideReticlesInPlay:![ROGMacroStore hideReticlesInPlay]];
    [self rebuildTriggersAndReticles];
    [self refreshStudio];
}
- (void)onResetDefaults {
    [[ROGMacroEngine shared] stopAll];
    _profiles = [ROGTriggerProfile defaultProfiles];
    [ROGMacroStore saveProfiles:_profiles];
    [ROGMacroStore setActiveProfileId:_profiles.firstObject.pid];
    [self rebuildTriggersAndReticles];
    [self refreshStudio];
}

@end

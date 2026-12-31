#import "ROGOverlayUI.h"
#import "ROGProfileModel.h"
#import "ROGMacroEngine.h"
#import "ROGLicenseGate.h"
#import "ROGTouchInjector.h"
#import <WebKit/WebKit.h>

// Trigger button that supports Aim-Drag: holding the button fires the macro AND forwards
// finger movement to the game WKWebView (slot 4) so the player can pan/aim smoothly while shooting.
@interface ROGTriggerPadButton : UIButton
@property (nonatomic, weak) UIView *coordCanvas;
@property (nonatomic, copy) void (^onPadDown)(ROGTriggerPadButton *btn);
@property (nonatomic, copy) void (^onPadUp)(ROGTriggerPadButton *btn);
@end

@implementation ROGTriggerPadButton {
    BOOL _trackingAim;
}

- (CGPoint)normPointForTouch:(UITouch *)t {
    UIView *cv = self.coordCanvas ?: self.superview;
    if (!cv) return CGPointMake(0.5, 0.5);
    CGPoint p = [t locationInView:cv];
    CGSize sz = cv.bounds.size;
    return CGPointMake(
        MAX(0.01, MIN(0.99, p.x / MAX(1.0, sz.width))),
        MAX(0.01, MIN(0.99, p.y / MAX(1.0, sz.height)))
    );
}

- (void)touchesBegan:(NSSet<UITouch *> *)touches withEvent:(UIEvent *)event {
    UITouch *t = touches.anyObject;
    if (t) {
        _trackingAim = YES;
        CGPoint np = [self normPointForTouch:t];
        [[ROGTouchInjector shared] touchDownAtSlot:4 normalizedPoint:np];
    }
    if (self.onPadDown) self.onPadDown(self);
}

- (void)touchesMoved:(NSSet<UITouch *> *)touches withEvent:(UIEvent *)event {
    UITouch *t = touches.anyObject;
    if (t && _trackingAim) {
        CGPoint np = [self normPointForTouch:t];
        [[ROGTouchInjector shared] touchMoveAtSlot:4 normalizedPoint:np];
    }
}

- (void)touchesEnded:(NSSet<UITouch *> *)touches withEvent:(UIEvent *)event {
    if (_trackingAim) {
        _trackingAim = NO;
        [[ROGTouchInjector shared] touchUpAtSlot:4];
    }
    if (self.onPadUp) self.onPadUp(self);
}

- (void)touchesCancelled:(NSSet<UITouch *> *)touches withEvent:(UIEvent *)event {
    if (_trackingAim) {
        _trackingAim = NO;
        [[ROGTouchInjector shared] touchUpAtSlot:4];
    }
    if (self.onPadUp) self.onPadUp(self);
}

@end

// Pass-through overlay UIView: ONLY intercepts touches on our own interactive views,
// leaving all game touches (left joystick, aiming, HUD) 100% untouched — with ZERO second UIWindow!
@interface ROGPassthroughView : UIView
@end

@implementation ROGPassthroughView
- (UIView *)hitTest:(CGPoint)point withEvent:(UIEvent *)event {
    UIView *hit = [super hitTest:point withEvent:event];
    if (!hit || hit == self) return nil;
    return hit;
}
@end

@interface ROGStudioWeakProxy : NSObject <WKScriptMessageHandler>
@property (nonatomic, weak) id<WKScriptMessageHandler> target;
@end

@implementation ROGStudioWeakProxy
- (void)userContentController:(WKUserContentController *)ucc didReceiveScriptMessage:(WKScriptMessage *)message {
    [self.target userContentController:ucc didReceiveScriptMessage:message];
}
@end

typedef NS_ENUM(NSInteger, ROGEdge) {
    ROGEdgeTop = 0,
    ROGEdgeLeft = 1,
    ROGEdgeRight = 2
};

@interface ROGOverlayUI () <WKScriptMessageHandler, WKNavigationDelegate>
@end

@implementation ROGOverlayUI {
    __weak UIViewController *_hostVC;
    ROGPassthroughView *_canvas;
    NSMutableArray<ROGTriggerProfile *> *_profiles;
    BOOL _visible;
    BOOL _editMode;
    BOOL _dockOpen;
    BOOL _studioOpen;
    ROGEdge _wolfEdge;

    UIButton *_wolfBtn;
    UIView *_dockView;
    UIView *_editPill;
    NSString *_editSelectedPid;
    UILabel *_editSelLbl;
    UISlider *_editSizeSlider;
    UISlider *_editAlphaSlider;
    UILabel *_editSizeVal;
    UILabel *_editAlphaVal;
    UIView *_studioBackdrop;
    UIView *_studioPanel;
    WKWebView *_studioWebView;
    UIView *_crosshairView;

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

- (UIViewController *)findHostVC {
    if (@available(iOS 13.0, *)) {
        for (UIScene *s in UIApplication.sharedApplication.connectedScenes) {
            if (![s isKindOfClass:UIWindowScene.class]) continue;
            UIWindowScene *ws = (UIWindowScene *)s;
            for (UIWindow *w in ws.windows) {
                if (w.isKeyWindow && w.rootViewController) return w.rootViewController;
            }
            if (ws.windows.firstObject.rootViewController) return ws.windows.firstObject.rootViewController;
        }
    }
    return nil;
}

- (void)show {
    if (_visible) return;
    UIViewController *hostVC = [self findHostVC];
    if (!hostVC || !hostVC.view) return;
    _hostVC = hostVC;
    _visible = YES;
    _profiles = [ROGMacroStore loadProfiles];
    NSArray<NSDictionary *> *srvDefs = [ROGLicenseGate shared].liveDefaultProfiles;
    if (_profiles.count == 0 && srvDefs.count > 0) {
        _profiles = [ROGTriggerProfile profilesFromServerDefs:srvDefs];
        [ROGMacroStore saveProfiles:_profiles];
        if (_profiles.firstObject) [ROGMacroStore setActiveProfileId:_profiles.firstObject.pid];
    }

    _canvas = [[ROGPassthroughView alloc] initWithFrame:hostVC.view.bounds];
    _canvas.autoresizingMask = UIViewAutoresizingFlexibleWidth | UIViewAutoresizingFlexibleHeight;
    _canvas.backgroundColor = UIColor.clearColor;
    _canvas.multipleTouchEnabled = YES;
    _canvas.exclusiveTouch = NO;
    [hostVC.view addSubview:_canvas];

    [self buildWolfIcon];
    [self rebuildCrosshair];
    [self rebuildTriggersAndReticles];
}

- (void)hideAll {
    [[ROGMacroEngine shared] stopAll];
    [self teardownStudioPanel];
    _visible = NO;
    _editMode = NO;
    _dockOpen = NO;
    [_canvas removeFromSuperview];
    _canvas = nil;
    _hostVC = nil;
    _wolfBtn = nil;
    _dockView = nil;
    _editPill = nil;
    [_crosshairView removeFromSuperview];
    _crosshairView = nil;
    [_triggerBtns removeAllObjects];
    [_reticleViews removeAllObjects];
}

#pragma mark - Cyber Wolf 3-Edge Peeking Icon

- (UIImage *)wolfImageForEdge:(ROGEdge)edge {
    NSString *name = (edge == ROGEdgeLeft) ? @"ic_wolf_left" : (edge == ROGEdgeRight ? @"ic_wolf_right" : @"ic_wolf_top");
    NSString *path = [[NSBundle mainBundle] pathForResource:name ofType:@"png"];
    return path ? [UIImage imageWithContentsOfFile:path] : nil;
}

- (void)applyWolfSpriteForEdge:(ROGEdge)edge {
    UIImage *img = [self wolfImageForEdge:edge];
    if (img) {
        [_wolfBtn setImage:img forState:UIControlStateNormal];
        [_wolfBtn setTitle:@"" forState:UIControlStateNormal];
        _wolfBtn.imageView.contentMode = UIViewContentModeScaleAspectFit;
        _wolfBtn.backgroundColor = UIColor.clearColor;
        _wolfBtn.layer.borderWidth = 0;
        _wolfBtn.layer.cornerRadius = 0;
    } else {
        [_wolfBtn setImage:nil forState:UIControlStateNormal];
        [_wolfBtn setTitle:@"ROG" forState:UIControlStateNormal];
        [_wolfBtn setTitleColor:[ROGMacroStore colorFromHex:0xE9D5FF alpha:1.0] forState:UIControlStateNormal];
        _wolfBtn.titleLabel.font = [UIFont boldSystemFontOfSize:12];
        _wolfBtn.backgroundColor = [ROGMacroStore colorFromHex:0x141026 alpha:0.92];
        _wolfBtn.layer.borderWidth = 1.5;
        _wolfBtn.layer.borderColor = [ROGMacroStore colorFromHex:0xA855F7 alpha:0.9].CGColor;
        _wolfBtn.layer.cornerRadius = 12;
        if (edge == ROGEdgeTop) _wolfBtn.layer.maskedCorners = kCALayerMinXMaxYCorner | kCALayerMaxXMaxYCorner;
        else if (edge == ROGEdgeLeft) _wolfBtn.layer.maskedCorners = kCALayerMaxXMinYCorner | kCALayerMaxXMaxYCorner;
        else _wolfBtn.layer.maskedCorners = kCALayerMinXMinYCorner | kCALayerMinXMaxYCorner;
    }
}

- (void)buildWolfIcon {
    _wolfEdge = ROGEdgeTop;
    _wolfBtn = [UIButton buttonWithType:UIButtonTypeCustom];
    _wolfBtn.frame = CGRectMake(_canvas.bounds.size.width * 0.25, 0, 72, 46);
    _wolfBtn.alpha = [ROGMacroStore wolfAlpha];
    [self applyWolfSpriteForEdge:ROGEdgeTop];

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
    if (_studioOpen) {
        [self teardownStudioPanel];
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
            target = CGRectMake(MAX(16, MIN(sz.width - 88, _wolfBtn.frame.origin.x)), 0, 72, 46);
        } else if (dLeft <= dRight) {
            _wolfEdge = ROGEdgeLeft;
            target = CGRectMake(0, MAX(16, MIN(sz.height - 88, _wolfBtn.frame.origin.y)), 46, 72);
        } else {
            _wolfEdge = ROGEdgeRight;
            target = CGRectMake(sz.width - 46, MAX(16, MIN(sz.height - 88, _wolfBtn.frame.origin.y)), 46, 72);
        }
        [self applyWolfSpriteForEdge:_wolfEdge];
        [UIView animateWithDuration:0.18 animations:^{ self->_wolfBtn.frame = target; }];
    }
}

- (void)showDock {
    [_dockView removeFromSuperview];
    BOOL hasMultiServer = [ROGLicenseGate shared].availableGames.count > 1;
    CGFloat w = hasMultiServer ? 304 : 224, h = 40;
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

    UIButton *bMove = [self pillBtn:@"ย้ายปุ่ม" frame:CGRectMake(6, 5, 76, 30) bg:0x3A2A10 border:0xF59E0B];
    [bMove addTarget:self action:@selector(onDockMove) forControlEvents:UIControlEventTouchUpInside];
    [_dockView addSubview:bMove];

    UIButton *bStudio = [self pillBtn:_studioOpen ? @"ปิดเมนู" : @"มาโคร" frame:CGRectMake(88, 5, 86, 30) bg:0x2B194C border:0xA855F7];
    [bStudio addTarget:self action:@selector(onDockStudio) forControlEvents:UIControlEventTouchUpInside];
    [_dockView addSubview:bStudio];

    CGFloat closeX = 180;
    if (hasMultiServer) {
        UIButton *bServer = [self pillBtn:@"เซิร์ฟ" frame:CGRectMake(180, 5, 74, 30) bg:0x0E2A3A border:0x38BDF8];
        [bServer addTarget:self action:@selector(onDockSwitchServer) forControlEvents:UIControlEventTouchUpInside];
        [_dockView addSubview:bServer];
        closeX = 260;
    }

    UIButton *bClose = [self pillBtn:@"×" frame:CGRectMake(closeX, 5, 38, 30) bg:0x45161B border:0xEF4444];
    [bClose addTarget:self action:@selector(onDockHideTriggers) forControlEvents:UIControlEventTouchUpInside];
    [_dockView addSubview:bClose];

    [_canvas addSubview:_dockView];
}

- (void)onDockSwitchServer {
    _dockOpen = NO; [_dockView removeFromSuperview]; _dockView = nil;
    [[NSNotificationCenter defaultCenter] postNotificationName:@"ROGOpenServerSwitcherNotification" object:nil];
}

- (void)onDockMove {
    _dockOpen = NO; [_dockView removeFromSuperview]; _dockView = nil;
    [self setEditMode:YES];
}

- (void)onDockStudio {
    _dockOpen = NO; [_dockView removeFromSuperview]; _dockView = nil;
    if (_studioOpen) [self teardownStudioPanel];
    else [self openStudioPanel];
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
        [self teardownStudioPanel];
        ROGTriggerProfile *act = [self activeProfile];
        _editSelectedPid = act ? act.pid : (_profiles.firstObject ? _profiles.firstObject.pid : nil);
        [self showEditPill];
        [self syncEditInspector];
    } else {
        [_editPill removeFromSuperview]; _editPill = nil;
        _editSelLbl = nil; _editSizeSlider = nil; _editAlphaSlider = nil;
        _editSizeVal = nil; _editAlphaVal = nil;
        [ROGMacroStore saveProfiles:_profiles];
    }
    [self rebuildTriggersAndReticles];
}

- (ROGTriggerProfile *)editSelectedProfile {
    for (ROGTriggerProfile *p in _profiles) {
        if ([p.pid isEqualToString:_editSelectedPid]) return p;
    }
    return [self activeProfile] ?: _profiles.firstObject;
}

- (void)showEditPill {
    [_editPill removeFromSuperview];
    CGFloat w = MIN(350, MAX(300, _canvas.bounds.size.width - 24));
    CGFloat h = 96;
    _editPill = [[UIView alloc] initWithFrame:CGRectMake((_canvas.bounds.size.width - w) * 0.5, 10, w, h)];
    _editPill.backgroundColor = [ROGMacroStore colorFromHex:0x100D1C alpha:0.95];
    _editPill.layer.cornerRadius = 16;
    _editPill.layer.borderWidth = 1.2;
    _editPill.layer.borderColor = [ROGMacroStore colorFromHex:0xFBBF24 alpha:1.0].CGColor;

    _editSelLbl = [[UILabel alloc] initWithFrame:CGRectMake(12, 8, w - 114, 24)];
    _editSelLbl.text = @"โหมดย้ายปุ่ม — แตะปุ่มเพื่อปรับ";
    _editSelLbl.textColor = [ROGMacroStore colorFromHex:0xFEF08A alpha:1.0];
    _editSelLbl.font = [UIFont boldSystemFontOfSize:12];
    [_editPill addSubview:_editSelLbl];

    UIButton *done = [UIButton buttonWithType:UIButtonTypeSystem];
    done.frame = CGRectMake(w - 96, 6, 86, 28);
    [done setTitle:@"ล็อกตำแหน่ง" forState:UIControlStateNormal];
    [done setTitleColor:[ROGMacroStore colorFromHex:0x09070E alpha:1.0] forState:UIControlStateNormal];
    done.titleLabel.font = [UIFont boldSystemFontOfSize:11.5];
    done.backgroundColor = [ROGMacroStore colorFromHex:0xF59E0B alpha:1.0];
    done.layer.cornerRadius = 14;
    [done addTarget:self action:@selector(onEditDone) forControlEvents:UIControlEventTouchUpInside];
    [_editPill addSubview:done];

    UILabel *szLbl = [[UILabel alloc] initWithFrame:CGRectMake(12, 39, 44, 22)];
    szLbl.text = @"ขนาด";
    szLbl.textColor = [UIColor colorWithWhite:0.85 alpha:1.0];
    szLbl.font = [UIFont systemFontOfSize:11 weight:UIFontWeightSemibold];
    [_editPill addSubview:szLbl];

    _editSizeSlider = [[UISlider alloc] initWithFrame:CGRectMake(56, 36, w - 114, 28)];
    _editSizeSlider.minimumValue = 36;
    _editSizeSlider.maximumValue = 120;
    _editSizeSlider.minimumTrackTintColor = [ROGMacroStore colorFromHex:0x22C55E alpha:1.0];
    [_editSizeSlider addTarget:self action:@selector(onEditSizeChanged:) forControlEvents:UIControlEventValueChanged];
    [_editPill addSubview:_editSizeSlider];

    _editSizeVal = [[UILabel alloc] initWithFrame:CGRectMake(w - 54, 39, 44, 22)];
    _editSizeVal.textColor = UIColor.whiteColor;
    _editSizeVal.font = [UIFont monospacedDigitSystemFontOfSize:11 weight:UIFontWeightBold];
    _editSizeVal.textAlignment = NSTextAlignmentRight;
    [_editPill addSubview:_editSizeVal];

    UILabel *opLbl = [[UILabel alloc] initWithFrame:CGRectMake(12, 67, 44, 22)];
    opLbl.text = @"โปร่งใส";
    opLbl.textColor = [UIColor colorWithWhite:0.85 alpha:1.0];
    opLbl.font = [UIFont systemFontOfSize:11 weight:UIFontWeightSemibold];
    [_editPill addSubview:opLbl];

    _editAlphaSlider = [[UISlider alloc] initWithFrame:CGRectMake(56, 64, w - 114, 28)];
    _editAlphaSlider.minimumValue = 0.15;
    _editAlphaSlider.maximumValue = 1.0;
    _editAlphaSlider.minimumTrackTintColor = [ROGMacroStore colorFromHex:0x38BDF8 alpha:1.0];
    [_editAlphaSlider addTarget:self action:@selector(onEditAlphaChanged:) forControlEvents:UIControlEventValueChanged];
    [_editPill addSubview:_editAlphaSlider];

    _editAlphaVal = [[UILabel alloc] initWithFrame:CGRectMake(w - 54, 67, 44, 22)];
    _editAlphaVal.textColor = UIColor.whiteColor;
    _editAlphaVal.font = [UIFont monospacedDigitSystemFontOfSize:11 weight:UIFontWeightBold];
    _editAlphaVal.textAlignment = NSTextAlignmentRight;
    [_editPill addSubview:_editAlphaVal];

    [_canvas addSubview:_editPill];
}

- (void)syncEditInspector {
    ROGTriggerProfile *p = [self editSelectedProfile];
    if (!p) return;
    _editSelLbl.text = [NSString stringWithFormat:@"กำลังปรับ: %@", p.name ?: p.badge ?: @""];
    _editSizeSlider.value = (float)MAX(36, MIN(120, p.sizePt));
    _editAlphaSlider.value = (float)MAX(0.15, MIN(1.0, p.alpha));
    _editSizeVal.text = [NSString stringWithFormat:@"%.0f", p.sizePt];
    _editAlphaVal.text = [NSString stringWithFormat:@"%.0f%%", p.alpha * 100.0];
}

- (void)onEditSelectTrigger:(UIButton *)btn {
    if (!_editMode || !btn.accessibilityIdentifier) return;
    _editSelectedPid = btn.accessibilityIdentifier;
    [ROGMacroStore setActiveProfileId:_editSelectedPid];
    [self syncEditInspector];
    [self rebuildTriggersAndReticles];
}

- (void)onEditSizeChanged:(UISlider *)sl {
    ROGTriggerProfile *p = [self editSelectedProfile];
    if (!p) return;
    p.sizePt = round(sl.value);
    _editSizeVal.text = [NSString stringWithFormat:@"%.0f", p.sizePt];
    UIButton *btn = _triggerBtns[p.pid];
    if (btn && _canvas) {
        CGSize sz = _canvas.bounds.size;
        CGFloat w = (p.buttonStyle == ROGButtonStylePill) ? (p.sizePt * 1.38) : p.sizePt;
        CGFloat h = (p.buttonStyle == ROGButtonStylePill) ? (p.sizePt * 0.66) : p.sizePt;
        btn.frame = CGRectMake(p.triggerX * sz.width - w * 0.5, p.triggerY * sz.height - h * 0.5, w, h);
    }
    [self refreshTriggerButtonStyles];
}

- (void)onEditAlphaChanged:(UISlider *)sl {
    ROGTriggerProfile *p = [self editSelectedProfile];
    if (!p) return;
    p.alpha = sl.value;
    _editAlphaVal.text = [NSString stringWithFormat:@"%.0f%%", p.alpha * 100.0];
    [self refreshTriggerButtonStyles];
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
    NSArray<ROGTriggerProfile *> *list = _profiles;

    for (ROGTriggerProfile *p in list) {
        if (!p) continue;
        if (!_editMode && !p.enabled) continue;

        BOOL showRetForThis = _editMode ? [p.pid isEqualToString:_editSelectedPid] : !hideRet;
        if (showRetForThis) {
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
        UIButton *btn = nil;
        if (_editMode) {
            btn = [UIButton buttonWithType:UIButtonTypeCustom];
            btn.frame = CGRectMake(p.triggerX * sz.width - w * 0.5, p.triggerY * sz.height - h * 0.5, w, h);
            [btn addTarget:self action:@selector(onEditSelectTrigger:) forControlEvents:UIControlEventTouchUpInside];
            UIPanGestureRecognizer *bp = [[UIPanGestureRecognizer alloc] initWithTarget:self action:@selector(onTriggerPan:)];
            [btn addGestureRecognizer:bp];
        } else {
            ROGTriggerPadButton *pad = [ROGTriggerPadButton buttonWithType:UIButtonTypeCustom];
            pad.frame = CGRectMake(p.triggerX * sz.width - w * 0.5, p.triggerY * sz.height - h * 0.5, w, h);
            pad.coordCanvas = _canvas;
            __weak typeof(self) weakSelf = self;
            pad.onPadDown = ^(ROGTriggerPadButton *b) { [weakSelf onTriggerDown:b]; };
            pad.onPadUp = ^(ROGTriggerPadButton *b) { [weakSelf onTriggerUp:b]; };
            btn = pad;
        }
        btn.multipleTouchEnabled = YES;
        btn.exclusiveTouch = NO;
        btn.titleLabel.numberOfLines = 2;
        btn.titleLabel.textAlignment = NSTextAlignmentCenter;
        btn.accessibilityIdentifier = p.pid;

        _triggerBtns[p.pid] = btn;
        [_canvas addSubview:btn];
    }
    [self refreshTriggerButtonStyles];
    if (_crosshairView) [_canvas bringSubviewToFront:_crosshairView];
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
            BOOL isSelEdit = [p.pid isEqualToString:_editSelectedPid];
            btn.backgroundColor = isSelEdit ? [ROGMacroStore colorFromHex:0x0F2B1D alpha:0.90] : [ROGMacroStore colorFromHex:0x2B200A alpha:0.85];
            btn.layer.borderColor = [ROGMacroStore colorFromHex:(isSelEdit ? 0x22C55E : 0xFDE047) alpha:1.0].CGColor;
            btn.layer.borderWidth = isSelEdit ? 3.0 : 1.8;
            [btn setTitle:[NSString stringWithFormat:@"%@\n%@", isSelEdit ? @"เลือก" : @"ย้าย", p.badge] forState:UIControlStateNormal];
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

#pragma mark - Center Crosshair Overlay

- (void)rebuildCrosshair {
    [_crosshairView removeFromSuperview];
    _crosshairView = nil;
    if (!_canvas) return;
    NSDictionary *cfg = [ROGMacroStore crosshairConfig];
    if (![cfg[@"enabled"] boolValue]) return;

    NSInteger style = [cfg[@"style"] integerValue]; // 0=Cross(+), 1=Dot, 2=Ring+Dot, 3=T-Shape, 4=X-Diagonal
    CGFloat sz = [cfg[@"size"] doubleValue];
    CGFloat th = [cfg[@"thickness"] doubleValue];
    CGFloat gap = [cfg[@"gap"] doubleValue];
    uint32_t colHex = (uint32_t)[cfg[@"color"] unsignedLongValue];
    CGFloat alpha = [cfg[@"alpha"] doubleValue];

    CGFloat box = MAX(72.0, (sz + gap) * 2.4 + 16.0);
    _crosshairView = [[UIView alloc] initWithFrame:CGRectMake((_canvas.bounds.size.width - box) * 0.5, (_canvas.bounds.size.height - box) * 0.5, box, box)];
    _crosshairView.autoresizingMask = UIViewAutoresizingFlexibleLeftMargin | UIViewAutoresizingFlexibleRightMargin | UIViewAutoresizingFlexibleTopMargin | UIViewAutoresizingFlexibleBottomMargin;
    _crosshairView.userInteractionEnabled = NO;
    _crosshairView.backgroundColor = UIColor.clearColor;
    _crosshairView.alpha = alpha;

    CGFloat c = box * 0.5;
    UIBezierPath *strokePath = [UIBezierPath bezierPath];
    UIBezierPath *fillPath = nil;
    CGFloat arm = sz * 0.5;
    CGFloat g = MAX(0.0, gap);
    if (style == 0) {
        // Cross (+) with configurable gap
        [strokePath moveToPoint:CGPointMake(c - g - arm, c)]; [strokePath addLineToPoint:CGPointMake(c - g, c)];
        [strokePath moveToPoint:CGPointMake(c + g, c)]; [strokePath addLineToPoint:CGPointMake(c + g + arm, c)];
        [strokePath moveToPoint:CGPointMake(c, c - g - arm)]; [strokePath addLineToPoint:CGPointMake(c, c - g)];
        [strokePath moveToPoint:CGPointMake(c, c + g)]; [strokePath addLineToPoint:CGPointMake(c, c + g + arm)];
    } else if (style == 1) {
        // Dot
        CGFloat r = MAX(2.0, sz * 0.24);
        fillPath = [UIBezierPath bezierPathWithOvalInRect:CGRectMake(c - r, c - r, r * 2, r * 2)];
    } else if (style == 2) {
        // Ring + center Dot (Android PBStealthLite style)
        CGFloat r = MAX(5.0, arm);
        [strokePath appendPath:[UIBezierPath bezierPathWithOvalInRect:CGRectMake(c - r, c - r, r * 2, r * 2)]];
        CGFloat dr = MAX(1.5, th * 0.85);
        fillPath = [UIBezierPath bezierPathWithOvalInRect:CGRectMake(c - dr, c - dr, dr * 2, dr * 2)];
    } else if (style == 3) {
        // T-Shape
        CGFloat tg = MAX(2.0, g);
        [strokePath moveToPoint:CGPointMake(c - tg - arm, c)]; [strokePath addLineToPoint:CGPointMake(c - tg, c)];
        [strokePath moveToPoint:CGPointMake(c + tg, c)]; [strokePath addLineToPoint:CGPointMake(c + tg + arm, c)];
        [strokePath moveToPoint:CGPointMake(c, c + tg)]; [strokePath addLineToPoint:CGPointMake(c, c + tg + arm)];
    } else if (style == 4) {
        // Diagonal X (Android PBStealthLite style)
        CGFloat d1 = MAX(2.0, g * 0.75);
        CGFloat d2 = d1 + arm * 0.82;
        [strokePath moveToPoint:CGPointMake(c - d2, c - d2)]; [strokePath addLineToPoint:CGPointMake(c - d1, c - d1)];
        [strokePath moveToPoint:CGPointMake(c + d1, c + d1)]; [strokePath addLineToPoint:CGPointMake(c + d2, c + d2)];
        [strokePath moveToPoint:CGPointMake(c + d2, c - d2)]; [strokePath addLineToPoint:CGPointMake(c + d1, c - d1)];
        [strokePath moveToPoint:CGPointMake(c - d1, c + d1)]; [strokePath addLineToPoint:CGPointMake(c - d2, c + d2)];
    }

    UIColor *col = [ROGMacroStore colorFromHex:colHex alpha:1.0];
    if (!strokePath.empty) {
        CAShapeLayer *outline = [CAShapeLayer layer];
        outline.path = strokePath.CGPath;
        outline.strokeColor = [UIColor colorWithWhite:0 alpha:0.78].CGColor;
        outline.fillColor = UIColor.clearColor.CGColor;
        outline.lineWidth = th + 2.0;
        outline.lineCap = kCALineCapRound;
        [_crosshairView.layer addSublayer:outline];

        CAShapeLayer *main = [CAShapeLayer layer];
        main.path = strokePath.CGPath;
        main.strokeColor = col.CGColor;
        main.fillColor = UIColor.clearColor.CGColor;
        main.lineWidth = th;
        main.lineCap = kCALineCapRound;
        [_crosshairView.layer addSublayer:main];
    }
    if (fillPath) {
        CAShapeLayer *dotOut = [CAShapeLayer layer];
        dotOut.path = fillPath.CGPath;
        dotOut.strokeColor = [UIColor colorWithWhite:0 alpha:0.78].CGColor;
        dotOut.fillColor = col.CGColor;
        dotOut.lineWidth = 1.6;
        [_crosshairView.layer addSublayer:dotOut];
    }

    [_canvas addSubview:_crosshairView];
    if (_wolfBtn) [_canvas bringSubviewToFront:_wolfBtn];
    if (_studioPanel) [_canvas bringSubviewToFront:_studioPanel];
}

#pragma mark - Cyber-Glass Trigger Studio (WKWebView — 1:1 Android Parity)

- (void)openStudioPanel {
    if (_studioPanel) {
        [self clampStudioPanelToSafeBounds];
        [self pushStudioState];
        return;
    }
    _studioOpen = YES;
    CGSize sz = _canvas.bounds.size;
    UIEdgeInsets safe = UIEdgeInsetsZero;
    if (@available(iOS 11.0, *)) {
        safe = _canvas.safeAreaInsets;
    }
    CGFloat availW = MAX(280.0, sz.width - safe.left - safe.right - 20.0);
    CGFloat availH = MAX(220.0, sz.height - safe.top - safe.bottom - 20.0);
    CGFloat w = MIN(508.0, MAX(310.0, availW * 0.84));
    CGFloat h = MIN(292.0, MAX(224.0, availH * 0.80));
    CGFloat cx = safe.left + (sz.width - safe.left - safe.right) * 0.5;
    CGFloat cy = safe.top + (sz.height - safe.top - safe.bottom) * 0.5;

    // Dimmed tap-outside backdrop: tapping anywhere outside the panel closes it immediately
    _studioBackdrop = [[UIView alloc] initWithFrame:_canvas.bounds];
    _studioBackdrop.autoresizingMask = UIViewAutoresizingFlexibleWidth | UIViewAutoresizingFlexibleHeight;
    _studioBackdrop.backgroundColor = [UIColor colorWithWhite:0 alpha:0.28];
    UITapGestureRecognizer *bgTap = [[UITapGestureRecognizer alloc] initWithTarget:self action:@selector(teardownStudioPanel)];
    [_studioBackdrop addGestureRecognizer:bgTap];
    [_canvas addSubview:_studioBackdrop];

    _studioPanel = [[UIView alloc] initWithFrame:CGRectMake(cx - w * 0.5, cy - h * 0.5, w, h)];
    _studioPanel.backgroundColor = UIColor.clearColor;
    _studioPanel.clipsToBounds = NO;

    WKWebViewConfiguration *cfg = [[WKWebViewConfiguration alloc] init];
    ROGStudioWeakProxy *proxy = [[ROGStudioWeakProxy alloc] init];
    proxy.target = self;
    [cfg.userContentController addScriptMessageHandler:proxy name:@"iosStudio"];

    _studioWebView = [[WKWebView alloc] initWithFrame:_studioPanel.bounds configuration:cfg];
    _studioWebView.autoresizingMask = UIViewAutoresizingFlexibleWidth | UIViewAutoresizingFlexibleHeight;
    _studioWebView.opaque = NO;
    _studioWebView.backgroundColor = UIColor.clearColor;
    _studioWebView.scrollView.backgroundColor = UIColor.clearColor;
    _studioWebView.scrollView.bounces = NO;
    _studioWebView.scrollView.scrollEnabled = NO;
    _studioWebView.navigationDelegate = self;
    [_studioPanel addSubview:_studioWebView];

    // Transparent top-left drag strip over the brand logo so user can reposition Studio safely inside screen bounds
    UIView *dragHandle = [[UIView alloc] initWithFrame:CGRectMake(0, 0, MIN(170.0, w * 0.36), 40.0)];
    dragHandle.backgroundColor = UIColor.clearColor;
    UIPanGestureRecognizer *hp = [[UIPanGestureRecognizer alloc] initWithTarget:self action:@selector(onStudioPan:)];
    [dragHandle addGestureRecognizer:hp];
    [_studioPanel addSubview:dragHandle];

    NSString *liveHtml = [ROGLicenseGate shared].liveStudioHtml;
    NSURL *resDir = [[NSBundle mainBundle] resourceURL];
    if (liveHtml.length > 0) {
        [_studioWebView loadHTMLString:liveHtml baseURL:resDir];
    }

    [_canvas addSubview:_studioPanel];
    if (_wolfBtn) [_canvas bringSubviewToFront:_wolfBtn];
}

- (void)teardownStudioPanel {
    _studioOpen = NO;
    if (_studioWebView) {
        [_studioWebView.configuration.userContentController removeScriptMessageHandlerForName:@"iosStudio"];
        _studioWebView.navigationDelegate = nil;
        [_studioWebView removeFromSuperview];
        _studioWebView = nil;
    }
    if (_studioPanel) {
        [_studioPanel removeFromSuperview];
        _studioPanel = nil;
    }
    if (_studioBackdrop) {
        [_studioBackdrop removeFromSuperview];
        _studioBackdrop = nil;
    }
}

- (void)clampStudioPanelToSafeBounds {
    if (!_studioPanel || !_canvas) return;
    CGSize sz = _canvas.bounds.size;
    UIEdgeInsets safe = UIEdgeInsetsZero;
    if (@available(iOS 11.0, *)) {
        safe = _canvas.safeAreaInsets;
    }
    CGFloat halfW = _studioPanel.bounds.size.width * 0.5;
    CGFloat halfH = _studioPanel.bounds.size.height * 0.5;
    CGFloat minX = safe.left + 8.0 + halfW;
    CGFloat maxX = sz.width - safe.right - 8.0 - halfW;
    CGFloat minY = safe.top + 8.0 + halfH;
    CGFloat maxY = sz.height - safe.bottom - 8.0 - halfH;
    if (minX > maxX) { minX = maxX = sz.width * 0.5; }
    if (minY > maxY) { minY = maxY = sz.height * 0.5; }
    CGPoint c = _studioPanel.center;
    c.x = MAX(minX, MIN(maxX, c.x));
    c.y = MAX(minY, MIN(maxY, c.y));
    _studioPanel.center = c;
}

- (void)onStudioPan:(UIPanGestureRecognizer *)g {
    if (!_studioPanel || !_canvas) return;
    CGPoint tr = [g translationInView:_canvas];
    CGPoint c = _studioPanel.center;
    c.x += tr.x;
    c.y += tr.y;
    _studioPanel.center = c;
    [self clampStudioPanelToSafeBounds];
    [g setTranslation:CGPointZero inView:_canvas];
}

- (void)pushStudioState {
    if (!_studioWebView) return;
    NSMutableArray *arr = [NSMutableArray arrayWithCapacity:_profiles.count];
    for (ROGTriggerProfile *p in _profiles) [arr addObject:[p toDict]];
    NSInteger maxHz = MAX(60, (NSInteger)UIScreen.mainScreen.maximumFramesPerSecond);
    NSDictionary *payload = @{
        @"activeId": [self activeProfile].pid ?: @"",
        @"wolfAlpha": @([ROGMacroStore wolfAlpha]),
        @"hideReticles": @([ROGMacroStore hideReticlesInPlay]),
        @"crosshair": [ROGMacroStore crosshairConfig],
        @"fps": [ROGMacroStore fpsConfig],
        @"maxHz": @(maxHz),
        @"profiles": arr
    };
    NSData *data = [NSJSONSerialization dataWithJSONObject:payload options:0 error:nil];
    if (!data) return;
    NSString *json = [[NSString alloc] initWithData:data encoding:NSUTF8StringEncoding];
    NSString *js = [NSString stringWithFormat:@"window.__studioSetState && window.__studioSetState(%@);", json];
    [_studioWebView evaluateJavaScript:js completionHandler:nil];
}

#pragma mark - WKNavigationDelegate

- (void)webView:(WKWebView *)webView didFinishNavigation:(WKNavigation *)navigation {
    [self pushStudioState];
}

#pragma mark - WKScriptMessageHandler

- (void)userContentController:(WKUserContentController *)userContentController didReceiveScriptMessage:(WKScriptMessage *)message {
    if (![message.name isEqualToString:@"iosStudio"]) return;
    if (![message.body isKindOfClass:NSDictionary.class]) return;
    NSDictionary *body = (NSDictionary *)message.body;
    NSString *action = [body[@"action"] isKindOfClass:NSString.class] ? body[@"action"] : @"";

    if ([action isEqualToString:@"close"]) {
        [self teardownStudioPanel];
        return;
    }
    if ([action isEqualToString:@"enterMoveMode"]) {
        [self setEditMode:YES];
        return;
    }
    if ([action isEqualToString:@"selectProfile"]) {
        NSString *pid = [body[@"pid"] isKindOfClass:NSString.class] ? body[@"pid"] : @"";
        if (pid.length > 0) [ROGMacroStore setActiveProfileId:pid];
        return;
    }
    if ([action isEqualToString:@"toggleEnabled"]) {
        NSString *pid = [body[@"pid"] isKindOfClass:NSString.class] ? body[@"pid"] : @"";
        ROGTriggerProfile *p = [self profileForId:pid];
        if (p) {
            p.enabled = [body[@"enabled"] boolValue];
            [ROGMacroStore saveProfiles:_profiles];
            [self rebuildTriggersAndReticles];
        }
        return;
    }
    if ([action isEqualToString:@"addProfile"]) {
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
        [self pushStudioState];
        return;
    }
    if ([action isEqualToString:@"duplicateProfile"]) {
        ROGTriggerProfile *cur = [self activeProfile];
        if (!cur) return;
        ROGTriggerProfile *cp = [ROGTriggerProfile fromDict:[cur toDict]];
        cp.pid = [NSString stringWithFormat:@"prof_%ld", (long)NSDate.date.timeIntervalSince1970];
        cp.name = [cur.name stringByAppendingString:@" (คัดลอก)"];
        cp.triggerX = MIN(0.88, cur.triggerX + 0.06);
        cp.triggerY = MIN(0.82, cur.triggerY + 0.06);
        [_profiles addObject:cp];
        [ROGMacroStore setActiveProfileId:cp.pid];
        [ROGMacroStore saveProfiles:_profiles];
        [self rebuildTriggersAndReticles];
        [self pushStudioState];
        return;
    }
    if ([action isEqualToString:@"renameProfile"]) {
        ROGTriggerProfile *cur = [self activeProfile];
        if (!cur || !_hostVC) return;
        UIAlertController *ac = [UIAlertController alertControllerWithTitle:@"เปลี่ยนชื่อโปรไฟล์" message:nil preferredStyle:UIAlertControllerStyleAlert];
        [ac addTextFieldWithConfigurationHandler:^(UITextField *tf) {
            tf.text = cur.name;
            tf.placeholder = @"ชื่อโปรไฟล์";
        }];
        [ac addAction:[UIAlertAction actionWithTitle:@"บันทึก" style:UIAlertActionStyleDefault handler:^(UIAlertAction *a) {
            NSString *n = [ac.textFields.firstObject.text stringByTrimmingCharactersInSet:NSCharacterSet.whitespaceAndNewlineCharacterSet];
            if (n.length > 0) {
                cur.name = n;
                cur.badge = n.length > 6 ? [n substringToIndex:6] : n;
                [ROGMacroStore saveProfiles:self->_profiles];
                [self refreshTriggerButtonStyles];
                [self pushStudioState];
            }
        }]];
        [ac addAction:[UIAlertAction actionWithTitle:@"ยกเลิก" style:UIAlertActionStyleCancel handler:nil]];
        [_hostVC presentViewController:ac animated:YES completion:nil];
        return;
    }
    if ([action isEqualToString:@"deleteProfile"]) {
        if (_profiles.count <= 1) return;
        ROGTriggerProfile *cur = [self activeProfile];
        if (!cur) return;
        [[ROGMacroEngine shared] stopAll];
        [_profiles removeObject:cur];
        [ROGMacroStore setActiveProfileId:_profiles.firstObject.pid];
        [ROGMacroStore saveProfiles:_profiles];
        [self rebuildTriggersAndReticles];
        [self pushStudioState];
        return;
    }
    if ([action isEqualToString:@"setMode"]) {
        ROGTriggerProfile *cur = [self activeProfile];
        if (cur) {
            cur.mode = (ROGMacroMode)[body[@"mode"] integerValue];
            [ROGMacroStore saveProfiles:_profiles];
            [self refreshTriggerButtonStyles];
        }
        return;
    }
    if ([action isEqualToString:@"updateStepTarget"]) {
        ROGTriggerProfile *cur = [self activeProfile];
        NSInteger idx = [body[@"index"] integerValue];
        NSString *tid = [body[@"targetId"] isKindOfClass:NSString.class] ? body[@"targetId"] : @"";
        if (cur && idx >= 0 && idx < (NSInteger)cur.steps.count && tid.length > 0) {
            cur.steps[idx].targetId = tid;
            [ROGMacroStore saveProfiles:_profiles];
            [self pushStudioState];
        }
        return;
    }
    if ([action isEqualToString:@"updateStepMs"]) {
        ROGTriggerProfile *cur = [self activeProfile];
        NSInteger idx = [body[@"index"] integerValue];
        NSInteger ms = MAX(1, MIN(10000, [body[@"durationMs"] integerValue]));
        if (cur && idx >= 0 && idx < (NSInteger)cur.steps.count) {
            cur.steps[idx].durationMs = ms;
            [ROGMacroStore saveProfiles:_profiles];
        }
        return;
    }
    if ([action isEqualToString:@"addStep"]) {
        ROGTriggerProfile *cur = [self activeProfile];
        NSInteger stType = [body[@"type"] integerValue];
        if (cur) {
            if (stType == ROGStepTypeSleep) [cur.steps addObject:[ROGMacroStep sleepMs:10]];
            else [cur.steps addObject:[ROGMacroStep tap:cur.targets.firstObject.tid ?: @"p1" ms:30]];
            [ROGMacroStore saveProfiles:_profiles];
        }
        return;
    }
    if ([action isEqualToString:@"deleteStep"]) {
        ROGTriggerProfile *cur = [self activeProfile];
        NSInteger idx = [body[@"index"] integerValue];
        if (cur && cur.steps.count > 1 && idx >= 0 && idx < (NSInteger)cur.steps.count) {
            [cur.steps removeObjectAtIndex:idx];
            [ROGMacroStore saveProfiles:_profiles];
        }
        return;
    }
    if ([action isEqualToString:@"reorderSteps"]) {
        ROGTriggerProfile *cur = [self activeProfile];
        NSInteger from = [body[@"from"] integerValue];
        NSInteger to = [body[@"to"] integerValue];
        if (cur && from != to && from >= 0 && to >= 0 && from < (NSInteger)cur.steps.count && to < (NSInteger)cur.steps.count) {
            ROGMacroStep *item = cur.steps[from];
            [cur.steps removeObjectAtIndex:from];
            [cur.steps insertObject:item atIndex:to];
            [ROGMacroStore saveProfiles:_profiles];
        }
        return;
    }
    if ([action isEqualToString:@"setRepeatGap"]) {
        ROGTriggerProfile *cur = [self activeProfile];
        if (cur) {
            cur.repeatGapMs = MAX(1, MIN(5000, [body[@"value"] integerValue]));
            [ROGMacroStore saveProfiles:_profiles];
        }
        return;
    }
    if ([action isEqualToString:@"renameTarget"]) {
        ROGTriggerProfile *cur = [self activeProfile];
        NSString *tid = [body[@"tid"] isKindOfClass:NSString.class] ? body[@"tid"] : @"";
        NSString *lbl = [body[@"label"] isKindOfClass:NSString.class] ? [body[@"label"] stringByTrimmingCharactersInSet:NSCharacterSet.whitespaceAndNewlineCharacterSet] : @"";
        if (cur && tid.length > 0 && lbl.length > 0) {
            for (ROGTargetPoint *tp in cur.targets) {
                if ([tp.tid isEqualToString:tid]) { tp.label = lbl; break; }
            }
            [ROGMacroStore saveProfiles:_profiles];
            [self rebuildTriggersAndReticles];
            [self pushStudioState];
        }
        return;
    }
    if ([action isEqualToString:@"addTarget"]) {
        ROGTriggerProfile *cur = [self activeProfile];
        if (cur && cur.targets.count < 4) {
            [cur addNewTarget];
            [ROGMacroStore saveProfiles:_profiles];
            [self rebuildTriggersAndReticles];
            [self pushStudioState];
        }
        return;
    }
    if ([action isEqualToString:@"removeLastTarget"]) {
        ROGTriggerProfile *cur = [self activeProfile];
        if (cur && cur.targets.count > 1) {
            [cur.targets removeLastObject];
            [ROGMacroStore saveProfiles:_profiles];
            [self rebuildTriggersAndReticles];
            [self pushStudioState];
        }
        return;
    }
    if ([action isEqualToString:@"setSize"]) {
        ROGTriggerProfile *cur = [self activeProfile];
        if (cur) {
            cur.sizePt = MAX(44.0, MIN(130.0, [body[@"value"] doubleValue]));
            [ROGMacroStore saveProfiles:_profiles];
            [self rebuildTriggersAndReticles];
        }
        return;
    }
    if ([action isEqualToString:@"setAlpha"]) {
        ROGTriggerProfile *cur = [self activeProfile];
        if (cur) {
            cur.alpha = MAX(0.05, MIN(1.0, [body[@"value"] doubleValue]));
            [ROGMacroStore saveProfiles:_profiles];
            [self refreshTriggerButtonStyles];
        }
        return;
    }
    if ([action isEqualToString:@"setStyle"]) {
        ROGTriggerProfile *cur = [self activeProfile];
        if (cur) {
            cur.buttonStyle = (ROGButtonStyle)[body[@"style"] integerValue];
            [ROGMacroStore saveProfiles:_profiles];
            [self rebuildTriggersAndReticles];
        }
        return;
    }
    if ([action isEqualToString:@"setColor"]) {
        ROGTriggerProfile *cur = [self activeProfile];
        if (cur) {
            cur.colorHex = (uint32_t)[body[@"colorHex"] unsignedLongValue];
            [ROGMacroStore saveProfiles:_profiles];
            [self refreshTriggerButtonStyles];
        }
        return;
    }
    if ([action isEqualToString:@"setWolfAlpha"]) {
        CGFloat a = MAX(0.05, MIN(1.0, [body[@"value"] doubleValue]));
        [ROGMacroStore setWolfAlpha:a];
        _wolfBtn.alpha = a;
        return;
    }
    if ([action isEqualToString:@"setHideReticles"]) {
        [ROGMacroStore setHideReticlesInPlay:[body[@"hide"] boolValue]];
        [self rebuildTriggersAndReticles];
        return;
    }
    if ([action isEqualToString:@"setCrosshair"]) {
        NSDictionary *cfg = [body[@"config"] isKindOfClass:NSDictionary.class] ? body[@"config"] : nil;
        if (cfg) {
            [ROGMacroStore setCrosshairConfig:cfg];
            [self rebuildCrosshair];
        }
        return;
    }
    if ([action isEqualToString:@"setFpsConfig"]) {
        NSDictionary *cfg = [body[@"config"] isKindOfClass:NSDictionary.class] ? body[@"config"] : nil;
        if (cfg) {
            [ROGMacroStore setFpsConfig:cfg];
            [[NSNotificationCenter defaultCenter] postNotificationName:@"ROGApplyFpsConfigNotification" object:nil];
        }
        return;
    }
    if ([action isEqualToString:@"cleanBrowser"]) {
        [self teardownStudioPanel];
        [[NSNotificationCenter defaultCenter] postNotificationName:@"ROGDeepCleanBrowserNotification" object:nil];
        return;
    }
    if ([action isEqualToString:@"exportProfile"]) {
        BOOL all = [body[@"all"] boolValue];
        ROGTriggerProfile *cur = [self activeProfile];
        NSString *code = all ? [ROGTriggerProfile exportApkCodeForProfiles:_profiles]
                             : (cur ? [ROGTriggerProfile exportApkCodeForProfile:cur] : @"");
        if (code.length > 0) {
            UIPasteboard.generalPasteboard.string = code;
            NSData *d = [NSJSONSerialization dataWithJSONObject:@{ @"code": code, @"all": @(all) } options:0 error:nil];
            NSString *json = d ? [[NSString alloc] initWithData:d encoding:NSUTF8StringEncoding] : @"{}";
            [_studioWebView evaluateJavaScript:[NSString stringWithFormat:@"window.__studioExportResult && window.__studioExportResult(%@);", json] completionHandler:nil];
        }
        return;
    }
    if ([action isEqualToString:@"readClipboard"]) {
        NSString *clip = UIPasteboard.generalPasteboard.string ?: @"";
        NSData *d = [NSJSONSerialization dataWithJSONObject:@{ @"text": clip } options:0 error:nil];
        NSString *json = d ? [[NSString alloc] initWithData:d encoding:NSUTF8StringEncoding] : @"{}";
        [_studioWebView evaluateJavaScript:[NSString stringWithFormat:@"window.__studioClipboard && window.__studioClipboard(%@);", json] completionHandler:nil];
        return;
    }
    if ([action isEqualToString:@"importProfile"]) {
        NSString *raw = [body[@"text"] isKindOfClass:NSString.class] ? body[@"text"] : @"";
        NSString *err = nil;
        NSArray<ROGTriggerProfile *> *imported = [ROGTriggerProfile importFromText:raw error:&err];
        if (imported.count > 0) {
            [_profiles addObjectsFromArray:imported];
            [ROGMacroStore setActiveProfileId:imported.firstObject.pid];
            [ROGMacroStore saveProfiles:_profiles];
            [self rebuildTriggersAndReticles];
            [self pushStudioState];
            NSData *d = [NSJSONSerialization dataWithJSONObject:@{ @"ok": @YES, @"count": @(imported.count) } options:0 error:nil];
            NSString *json = d ? [[NSString alloc] initWithData:d encoding:NSUTF8StringEncoding] : @"{}";
            [_studioWebView evaluateJavaScript:[NSString stringWithFormat:@"window.__studioImportResult && window.__studioImportResult(%@);", json] completionHandler:nil];
        } else {
            NSData *d = [NSJSONSerialization dataWithJSONObject:@{ @"ok": @NO, @"error": err ?: @"นำเข้าไม่สำเร็จ" } options:0 error:nil];
            NSString *json = d ? [[NSString alloc] initWithData:d encoding:NSUTF8StringEncoding] : @"{}";
            [_studioWebView evaluateJavaScript:[NSString stringWithFormat:@"window.__studioImportResult && window.__studioImportResult(%@);", json] completionHandler:nil];
        }
        return;
    }
    if ([action isEqualToString:@"resetDefaults"]) {
        [[ROGMacroEngine shared] stopAll];
        NSArray<NSDictionary *> *srvDefs = [ROGLicenseGate shared].liveDefaultProfiles;
        _profiles = (srvDefs.count > 0) ? [ROGTriggerProfile profilesFromServerDefs:srvDefs] : [ROGTriggerProfile defaultProfiles];
        [ROGMacroStore saveProfiles:_profiles];
        if (_profiles.firstObject) [ROGMacroStore setActiveProfileId:_profiles.firstObject.pid];
        [self rebuildTriggersAndReticles];
        [self pushStudioState];
        return;
    }
}

#pragma mark - Helpers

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

@end

#import "ROGWebGameViewController.h"
#import "ROGTouchInjector.h"
#import "ROGLicenseGate.h"
#import "ROGOverlayUI.h"

static NSString *const kPrefLastUrl = @"rog_ios_last_game_url";
static NSString *const kDefaultGameUrl = @"https://shootingpoint.xyz/";

static __weak ROGWebGameViewController *gSharedWebVC = nil;

// Injected into WKWebView at document start: dispatches simultaneous multi-touch TouchEvent + PointerEvent
// on virtual pointer IDs (100..103) without ever cancelling the player's physical fingers!
static NSString *const kRogTouchBridgeJS = @"(function(){\n"
"  if (window.__rogTouch) return;\n"
"  const active = new Map();\n"
"  function makeTouchList(arr){ arr.item = function(i){ return this[i] || null; }; return arr; }\n"
"  function fire(type, slot, nx, ny){\n"
"    const w = window.innerWidth || document.documentElement.clientWidth || 1;\n"
"    const h = window.innerHeight || document.documentElement.clientHeight || 1;\n"
"    const x = Math.max(1, Math.min(w - 1, nx * w));\n"
"    const y = Math.max(1, Math.min(h - 1, ny * h));\n"
"    const pid = 100 + (slot % 4);\n"
"    if (type === 'flush'){\n"
"      for (const s of Array.from(active.keys())) fire('up', s, 0.5, 0.5);\n"
"      return;\n"
"    }\n"
"    let target = (type === 'down') ? (document.elementFromPoint(x, y) || document.querySelector('canvas') || document.body) : (active.get(slot)?.target || document.elementFromPoint(x, y) || document.body);\n"
"    if (!target) return;\n"
"    let touchObj = null;\n"
"    try {\n"
"      touchObj = new Touch({ identifier: pid, target: target, clientX: x, clientY: y, pageX: x + window.scrollX, pageY: y + window.scrollY, screenX: x, screenY: y, radiusX: 12, radiusY: 12, force: type === 'up' ? 0 : 1 });\n"
"    } catch(_) {}\n"
"    if (type === 'down') active.set(slot, { target, x, y, touch: touchObj });\n"
"    else if (type === 'move' && active.has(slot)) { const st = active.get(slot); st.x = x; st.y = y; st.touch = touchObj; }\n"
"    else if (type === 'up') { if (!active.has(slot)) return; active.delete(slot); }\n"
"    const allTouches = Array.from(active.values()).map(v => v.touch).filter(Boolean);\n"
"    const changed = touchObj ? [touchObj] : [];\n"
"    const tType = type === 'down' ? 'touchstart' : (type === 'move' ? 'touchmove' : 'touchend');\n"
"    try {\n"
"      const te = new TouchEvent(tType, { bubbles: true, cancelable: true, composed: true, touches: allTouches, targetTouches: allTouches.filter(t => t.target === target), changedTouches: changed });\n"
"      target.dispatchEvent(te);\n"
"    } catch(_) {}\n"
"    const pType = type === 'down' ? 'pointerdown' : (type === 'move' ? 'pointermove' : 'pointerup');\n"
"    try {\n"
"      const pe = new PointerEvent(pType, { bubbles: true, cancelable: true, composed: true, pointerId: pid, pointerType: 'touch', isPrimary: false, clientX: x, clientY: y, buttons: type === 'up' ? 0 : 1, button: 0, pressure: type === 'up' ? 0 : 1 });\n"
"      target.dispatchEvent(pe);\n"
"    } catch(_) {}\n"
"    if (type === 'down' || type === 'up') {\n"
"      try {\n"
"        const me = new MouseEvent(type === 'down' ? 'mousedown' : 'mouseup', { bubbles: true, cancelable: true, clientX: x, clientY: y, button: 0, buttons: type === 'up' ? 0 : 1 });\n"
"        target.dispatchEvent(me);\n"
"        if (type === 'up') target.dispatchEvent(new MouseEvent('click', { bubbles: true, cancelable: true, clientX: x, clientY: y, button: 0 }));\n"
"      } catch(_) {}\n"
"    }\n"
"  }\n"
"  window.__rogTouch = fire;\n"
"})();\n";

@implementation ROGWebGameViewController {
    WKWebView *_webView;
    BOOL _bootstrapped;
}

+ (instancetype)shared {
    return gSharedWebVC;
}

- (void)viewDidLoad {
    [super viewDidLoad];
    gSharedWebVC = self;
    self.view.backgroundColor = [UIColor colorWithRed:0.03 green:0.02 blue:0.05 alpha:1.0];

    WKWebViewConfiguration *cfg = [[WKWebViewConfiguration alloc] init];
    cfg.allowsInlineMediaPlayback = YES;
    if (@available(iOS 10.0, *)) {
        cfg.mediaTypesRequiringUserActionForPlayback = WKAudiovisualMediaTypeNone;
    }
    WKUserContentController *ucc = [[WKUserContentController alloc] init];
    WKUserScript *touchScript = [[WKUserScript alloc] initWithSource:kRogTouchBridgeJS
                                                       injectionTime:WKUserScriptInjectionTimeAtDocumentStart
                                                    forMainFrameOnly:NO];
    [ucc addUserScript:touchScript];
    cfg.userContentController = ucc;

    _webView = [[WKWebView alloc] initWithFrame:self.view.bounds configuration:cfg];
    _webView.autoresizingMask = UIViewAutoresizingFlexibleWidth | UIViewAutoresizingFlexibleHeight;
    _webView.navigationDelegate = self;
    _webView.UIDelegate = self;
    _webView.opaque = NO;
    _webView.backgroundColor = self.view.backgroundColor;
    _webView.scrollView.bounces = NO;
    _webView.scrollView.contentInsetAdjustmentBehavior = UIScrollViewContentInsetAdjustmentNever;
    _webView.allowsBackForwardNavigationGestures = NO;
    [self.view addSubview:_webView];

    [ROGTouchInjector shared].webView = _webView;

    NSString *savedUrl = [[NSUserDefaults standardUserDefaults] stringForKey:kPrefLastUrl];
    [self loadGameURLString:(savedUrl.length > 0 ? savedUrl : kDefaultGameUrl)];
}

- (void)viewDidAppear:(BOOL)animated {
    [super viewDidAppear:animated];
    if (_bootstrapped) return;
    _bootstrapped = YES;
    dispatch_after(dispatch_time(DISPATCH_TIME_NOW, (int64_t)(0.6 * NSEC_PER_SEC)), dispatch_get_main_queue(), ^{
        [self startLicenseAndOverlay];
    });
}

- (void)startLicenseAndOverlay {
    ROGLicenseGate *gate = [ROGLicenseGate shared];
    if ([gate isLicensed]) {
        [[ROGOverlayUI shared] show];
        [gate startHeartbeatWithLostHandler:^(NSString *reason) {
            [[ROGOverlayUI shared] hideAll];
            [gate showActivationPromptWithMessage:reason onActivated:^{
                [[ROGOverlayUI shared] show];
            }];
        }];
    } else {
        [gate showActivationPromptWithMessage:nil onActivated:^{
            [[ROGOverlayUI shared] show];
            [gate startHeartbeatWithLostHandler:^(NSString *reason) {
                [[ROGOverlayUI shared] hideAll];
                [gate showActivationPromptWithMessage:reason onActivated:^{
                    [[ROGOverlayUI shared] show];
                }];
            }];
        }];
    }
}

- (void)loadGameURLString:(NSString *)urlStr {
    NSString *clean = [urlStr stringByTrimmingCharactersInSet:NSCharacterSet.whitespaceAndNewlineCharacterSet];
    if (clean.length == 0) clean = kDefaultGameUrl;
    if (![clean hasPrefix:@"http://"] && ![clean hasPrefix:@"https://"]) {
        clean = [@"https://" stringByAppendingString:clean];
    }
    NSURL *u = [NSURL URLWithString:clean];
    if (!u) return;
    [[NSUserDefaults standardUserDefaults] setObject:clean forKey:kPrefLastUrl];
    [_webView loadRequest:[NSURLRequest requestWithURL:u]];
}

- (void)reloadGame {
    [_webView reload];
}

- (void)presentGameUrlPicker {
    UIAlertController *ac = [UIAlertController alertControllerWithTitle:@"เลือกเว็บเกม"
                                                                message:@"เลือกเกมที่ต้องการเปิด หรือกรอก URL เว็บเกมเอง"
                                                         preferredStyle:UIAlertControllerStyleAlert];
    NSArray<NSArray<NSString *> *> *presets = @[
        @[@"Shooting Point", @"https://shootingpoint.xyz/"],
        @[@"Special Force GO", @"https://sfgo.net/"],
        @[@"PBMobile.ch", @"https://pbmobile.ch/"],
        @[@"SDPLUS (SF Plus)", @"https://sf-plus.co/"]
    ];
    for (NSArray<NSString *> *it in presets) {
        [ac addAction:[UIAlertAction actionWithTitle:it[0] style:UIAlertActionStyleDefault handler:^(UIAlertAction *a) {
            [self loadGameURLString:it[1]];
        }]];
    }
    [ac addAction:[UIAlertAction actionWithTitle:@"กรอก URL เว็บเกมเอง..." style:UIAlertActionStyleDefault handler:^(UIAlertAction *a) {
        UIAlertController *inAc = [UIAlertController alertControllerWithTitle:@"กรอก URL เว็บเกม" message:nil preferredStyle:UIAlertControllerStyleAlert];
        [inAc addTextFieldWithConfigurationHandler:^(UITextField *tf) {
            tf.placeholder = @"https://shootingpoint.xyz/";
            tf.keyboardType = UIKeyboardTypeURL;
            tf.text = [[NSUserDefaults standardUserDefaults] stringForKey:kPrefLastUrl] ?: kDefaultGameUrl;
        }];
        [inAc addAction:[UIAlertAction actionWithTitle:@"เปิดเว็บ" style:UIAlertActionStyleDefault handler:^(UIAlertAction *b) {
            [self loadGameURLString:inAc.textFields.firstObject.text];
        }]];
        [inAc addAction:[UIAlertAction actionWithTitle:@"ยกเลิก" style:UIAlertActionStyleCancel handler:nil]];
        [self presentViewController:inAc animated:YES completion:nil];
    }]];
    [ac addAction:[UIAlertAction actionWithTitle:@"รีโหลดหน้าเกม" style:UIAlertActionStyleDefault handler:^(UIAlertAction *a) {
        [self reloadGame];
    }]];
    [ac addAction:[UIAlertAction actionWithTitle:@"ปิด" style:UIAlertActionStyleCancel handler:nil]];
    [self presentViewController:ac animated:YES completion:nil];
}

- (BOOL)prefersStatusBarHidden { return YES; }
- (BOOL)prefersHomeIndicatorAutoHidden { return YES; }
- (UIInterfaceOrientationMask)supportedInterfaceOrientations {
    return UIInterfaceOrientationMaskLandscape | UIInterfaceOrientationMaskPortrait;
}

@end

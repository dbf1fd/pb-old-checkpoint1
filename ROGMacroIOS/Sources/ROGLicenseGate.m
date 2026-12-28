#import "ROGLicenseGate.h"
#import "ROGProfileModel.h"
#import <CommonCrypto/CommonDigest.h>
#import <WebKit/WebKit.h>

static NSString *const kLicServer = @"https://pb-license-server.l41nzxgen1c3.workers.dev";
static NSString *const kLicGame = @"";
static NSString *const kLicPlatform = @"ios_macro_ext";
static NSString *const kLicClient = @"ROGMacroOverlayIOS";
static NSString *const kLicVersion = @"1.2.0";

static NSString *const kPrefKey = @"rog_ios_lic_key";
static NSString *const kPrefExp = @"rog_ios_lic_exp";
static NSString *const kPrefUuid = @"rog_ios_lic_uuid";

@interface ROGLicenseWeakProxy : NSObject <WKScriptMessageHandler>
@property (nonatomic, weak) id<WKScriptMessageHandler> target;
@end

@implementation ROGLicenseWeakProxy
- (void)userContentController:(WKUserContentController *)ucc didReceiveScriptMessage:(WKScriptMessage *)message {
    [self.target userContentController:ucc didReceiveScriptMessage:message];
}
@end

@interface ROGLicenseGate () <WKScriptMessageHandler, WKNavigationDelegate>
@end

@implementation ROGLicenseGate {
    NSTimer *_hbTimer;
    void (^_lostHandler)(NSString *);
    UIView *_modalBackdrop;
    WKWebView *_loginWebView;
    NSString *_pendingNotice;
    void (^_onActivated)(void);
    NSString *_liveStudioHtml;
    NSString *_liveTouchBridgeJs;
    NSArray<NSDictionary *> *_liveDefaultProfiles;
    NSString *_activeGameKey;
    NSString *_activeGameUrl;
    NSArray<NSDictionary *> *_availableGames;
}

- (NSString *)liveStudioHtml { return _liveStudioHtml; }
- (NSString *)liveTouchBridgeJs { return _liveTouchBridgeJs; }
- (NSArray<NSDictionary *> *)liveDefaultProfiles { return _liveDefaultProfiles; }
- (NSString *)activeGameKey { return _activeGameKey.length > 0 ? _activeGameKey : @"shootingpoint"; }
- (NSString *)activeGameUrl { return _activeGameUrl.length > 0 ? _activeGameUrl : @"https://shootingpoint.xyz/"; }
- (NSArray<NSDictionary *> *)availableGames { return _availableGames ?: @[]; }

- (void)selectGameWithKey:(NSString *)gameKey url:(NSString *)gameUrl {
    if (gameKey.length > 0) _activeGameKey = [gameKey copy];
    if (gameUrl.length > 0) _activeGameUrl = [gameUrl copy];
}

- (void)clearLivePayload {
    _liveStudioHtml = nil;
    _liveTouchBridgeJs = nil;
    _liveDefaultProfiles = nil;
    _activeGameKey = nil;
    _activeGameUrl = nil;
    _availableGames = nil;
}

+ (instancetype)shared {
    static ROGLicenseGate *inst;
    static dispatch_once_t onceToken;
    dispatch_once(&onceToken, ^{ inst = [[ROGLicenseGate alloc] init]; });
    return inst;
}

- (NSString *)savedKey {
    return [[NSUserDefaults standardUserDefaults] stringForKey:kPrefKey] ?: @"";
}

- (BOOL)isLicensed {
    if (self.savedKey.length < 6) return NO;
    long long exp = (long long)[[NSUserDefaults standardUserDefaults] doubleForKey:kPrefExp];
    if (exp <= 0) return YES;
    return ((long long)[[NSDate date] timeIntervalSince1970]) < exp;
}

- (void)clearLicense {
    NSUserDefaults *ud = [NSUserDefaults standardUserDefaults];
    [ud removeObjectForKey:kPrefKey];
    [ud removeObjectForKey:kPrefExp];
}

- (NSString *)hwid {
    NSUserDefaults *ud = [NSUserDefaults standardUserDefaults];
    NSString *uuid = [ud stringForKey:kPrefUuid];
    if (uuid.length == 0) {
        uuid = [[NSUUID UUID] UUIDString];
        [ud setObject:uuid forKey:kPrefUuid];
    }
    NSString *vendor = UIDevice.currentDevice.identifierForVendor.UUIDString ?: @"none";
    NSString *raw = [NSString stringWithFormat:@"%@|%@", vendor, uuid];
    NSData *data = [raw dataUsingEncoding:NSUTF8StringEncoding];
    unsigned char digest[CC_SHA256_DIGEST_LENGTH];
    CC_SHA256(data.bytes, (CC_LONG)data.length, digest);
    NSMutableString *hex = [NSMutableString stringWithCapacity:CC_SHA256_DIGEST_LENGTH * 2];
    for (int i = 0; i < CC_SHA256_DIGEST_LENGTH; i++) [hex appendFormat:@"%02x", digest[i]];
    return hex;
}

- (NSString *)humanReason:(NSString *)r {
    if ([r isEqualToString:@"key_not_found"]) return @"ไม่พบคีย์นี้";
    if ([r isEqualToString:@"expired"] || [r isEqualToString:@"key_expired"]) return @"คีย์หมดอายุแล้ว";
    if ([r isEqualToString:@"disabled"] || [r isEqualToString:@"banned"] || [r isEqualToString:@"revoked"] || [r isEqualToString:@"key_revoked"]) return @"คีย์ถูกระงับ";
    if ([r isEqualToString:@"frozen"] || [r isEqualToString:@"key_frozen"]) return @"คีย์ถูกพักการใช้งาน";
    if ([r isEqualToString:@"locked"] || [r isEqualToString:@"hwid_mismatch"]) return @"คีย์นี้ผูกกับอุปกรณ์อื่นอยู่";
    if ([r isEqualToString:@"wrong_game"]) return @"คีย์นี้ไม่ได้เปิดสำหรับเกมนี้";
    if ([r isEqualToString:@"wrong_platform"]) return @"คีย์นี้ไม่ได้เปิดสำหรับ IOS-MACRO_EXTERNAL";
    if ([r isEqualToString:@"ip_banned"]) return @"IP นี้ถูกระงับการใช้งาน";
    return r.length > 0 ? r : @"คีย์ไม่ถูกต้อง";
}

- (void)postPath:(NSString *)path key:(NSString *)key store:(BOOL)store completion:(void (^)(BOOL ok, BOOL rejected, NSString *msg))cb {
    NSURL *url = [NSURL URLWithString:[kLicServer stringByAppendingString:path]];
    NSMutableURLRequest *req = [NSMutableURLRequest requestWithURL:url];
    req.HTTPMethod = @"POST";
    req.timeoutInterval = 14.0;
    [req setValue:@"application/json" forHTTPHeaderField:@"Content-Type"];
    [req setValue:[NSString stringWithFormat:@"%@/%@", kLicClient, kLicVersion] forHTTPHeaderField:@"User-Agent"];

    NSDictionary *payload = @{
        @"key": key, @"hwid": [self hwid], @"game": kLicGame,
        @"platform": kLicPlatform, @"client": kLicClient, @"app_version": kLicVersion
    };
    req.HTTPBody = [NSJSONSerialization dataWithJSONObject:payload options:0 error:nil];

    [[NSURLSession.sharedSession dataTaskWithRequest:req completionHandler:^(NSData *data, NSURLResponse *resp, NSError *err) {
        if (err || ![resp isKindOfClass:NSHTTPURLResponse.class]) {
            dispatch_async(dispatch_get_main_queue(), ^{ cb(NO, NO, @"เชื่อมต่อเซิร์ฟเวอร์ไม่ได้ กรุณาตรวจอินเทอร์เน็ต"); });
            return;
        }
        NSInteger code = ((NSHTTPURLResponse *)resp).statusCode;
        NSDictionary *json = data ? [NSJSONSerialization JSONObjectWithData:data options:0 error:nil] : nil;
        if (![json isKindOfClass:NSDictionary.class]) json = nil;

        if (code >= 200 && code < 300 && [json[@"ok"] boolValue]) {
            double exp = [json[@"expires_at"] doubleValue];
            NSUserDefaults *ud = [NSUserDefaults standardUserDefaults];
            if (store) [ud setObject:key forKey:kPrefKey];
            [ud setDouble:exp forKey:kPrefExp];
            dispatch_async(dispatch_get_main_queue(), ^{ cb(YES, NO, @""); });
            return;
        }
        if (code == 401 || code == 403 || code == 404) {
            NSString *reason = [json[@"reason"] isKindOfClass:NSString.class] ? json[@"reason"] : @"unauthorized";
            dispatch_async(dispatch_get_main_queue(), ^{ cb(NO, YES, [self humanReason:reason]); });
            return;
        }
        NSString *msg = [json[@"message"] isKindOfClass:NSString.class] ? json[@"message"] : [NSString stringWithFormat:@"เซิร์ฟเวอร์ขัดข้อง (HTTP %ld)", (long)code];
        dispatch_async(dispatch_get_main_queue(), ^{ cb(NO, NO, msg); });
    }] resume];
}

- (void)fetchLivePayloadWithKey:(NSString *)key completion:(void (^)(BOOL ok, NSString *msg))completion {
    NSURL *url = [NSURL URLWithString:[kLicServer stringByAppendingString:@"/api/v1/payload/ios-macro"]];
    NSMutableURLRequest *req = [NSMutableURLRequest requestWithURL:url];
    req.HTTPMethod = @"POST";
    req.timeoutInterval = 18.0;
    [req setValue:@"application/json" forHTTPHeaderField:@"Content-Type"];
    [req setValue:[NSString stringWithFormat:@"%@/%@", kLicClient, kLicVersion] forHTTPHeaderField:@"User-Agent"];
    NSDictionary *payload = @{ @"key": key, @"hwid": [self hwid], @"game": kLicGame, @"platform": kLicPlatform, @"app_version": kLicVersion };
    req.HTTPBody = [NSJSONSerialization dataWithJSONObject:payload options:0 error:nil];

    [[NSURLSession.sharedSession dataTaskWithRequest:req completionHandler:^(NSData *data, NSURLResponse *resp, NSError *err) {
        if (err || ![resp isKindOfClass:NSHTTPURLResponse.class]) {
            dispatch_async(dispatch_get_main_queue(), ^{ completion(NO, @"ดาวน์โหลดระบบไม่สำเร็จ กรุณาตรวจอินเทอร์เน็ต"); });
            return;
        }
        NSInteger code = ((NSHTTPURLResponse *)resp).statusCode;
        NSDictionary *json = data ? [NSJSONSerialization JSONObjectWithData:data options:0 error:nil] : nil;
        if (![json isKindOfClass:NSDictionary.class]) json = nil;
        NSString *html = [json[@"studio_html"] isKindOfClass:NSString.class] ? json[@"studio_html"] : @"";
        NSString *js = [json[@"touch_bridge_js"] isKindOfClass:NSString.class] ? json[@"touch_bridge_js"] : @"";
        NSArray *defs = [json[@"default_profiles"] isKindOfClass:NSArray.class] ? json[@"default_profiles"] : nil;
        NSString *gKey = [json[@"game"] isKindOfClass:NSString.class] ? json[@"game"] : @"shootingpoint";
        NSString *gUrl = [json[@"game_url"] isKindOfClass:NSString.class] ? json[@"game_url"] : @"https://shootingpoint.xyz/";
        NSArray *avail = [json[@"available_games"] isKindOfClass:NSArray.class] ? json[@"available_games"] : @[];
        if (code >= 200 && code < 300 && [json[@"ok"] boolValue] && html.length > 100) {
            dispatch_async(dispatch_get_main_queue(), ^{
                self->_liveStudioHtml = [html copy];
                self->_liveTouchBridgeJs = [js copy];
                self->_liveDefaultProfiles = defs;
                self->_activeGameKey = [gKey copy];
                self->_activeGameUrl = [gUrl copy];
                self->_availableGames = avail;
                completion(YES, @"");
            });
            return;
        }
        NSString *reason = [json[@"reason"] isKindOfClass:NSString.class] ? json[@"reason"] : @"payload_error";
        dispatch_async(dispatch_get_main_queue(), ^{ completion(NO, [self humanReason:reason]); });
    }] resume];
}

- (void)activateWithKey:(NSString *)rawKey completion:(void (^)(BOOL, NSString *))completion {
    NSString *key = [[rawKey ?: @"" stringByTrimmingCharactersInSet:NSCharacterSet.whitespaceAndNewlineCharacterSet] uppercaseString];
    if (key.length < 6) {
        if (completion) completion(NO, @"กรุณากรอกคีย์ให้ครบ");
        return;
    }
    [self clearLivePayload];
    [self postPath:@"/api/v1/activate" key:key store:YES completion:^(BOOL ok, BOOL rejected, NSString *msg) {
        if (!ok) {
            if (completion) completion(NO, msg);
            return;
        }
        [self fetchLivePayloadWithKey:key completion:^(BOOL pOk, NSString *pMsg) {
            if (completion) completion(pOk, pMsg);
        }];
    }];
}

- (void)startHeartbeatWithLostHandler:(void (^)(NSString *))onLost {
    _lostHandler = [onLost copy];
    [_hbTimer invalidate];
    [self runHeartbeatTick];
    _hbTimer = [NSTimer scheduledTimerWithTimeInterval:300.0 target:self selector:@selector(runHeartbeatTick) userInfo:nil repeats:YES];
}

- (void)runHeartbeatTick {
    NSString *key = self.savedKey;
    if (key.length < 6) return;
    [self postPath:@"/api/v1/heartbeat" key:key store:NO completion:^(BOOL ok, BOOL rejected, NSString *msg) {
        if (rejected) {
            if ([key isEqualToString:self.savedKey]) [self clearLicense];
            [self clearLivePayload];
            [self->_hbTimer invalidate];
            self->_hbTimer = nil;
            if (self->_lostHandler) self->_lostHandler(msg);
        }
    }];
}

- (UIView *)activeHostView {
    if (@available(iOS 13.0, *)) {
        for (UIScene *s in UIApplication.sharedApplication.connectedScenes) {
            if (![s isKindOfClass:UIWindowScene.class]) continue;
            UIWindowScene *ws = (UIWindowScene *)s;
            for (UIWindow *w in ws.windows) {
                if (w.isKeyWindow && w.rootViewController.view) return w.rootViewController.view;
            }
            if (ws.windows.firstObject.rootViewController.view) return ws.windows.firstObject.rootViewController.view;
        }
    }
    return nil;
}

- (NSString *)jsStringLiteral:(NSString *)s {
    if (!s) return @"\"\"";
    NSData *d = [NSJSONSerialization dataWithJSONObject:@[s] options:0 error:nil];
    if (!d) return @"\"\"";
    NSString *arr = [[NSString alloc] initWithData:d encoding:NSUTF8StringEncoding];
    if (arr.length >= 2) return [arr substringWithRange:NSMakeRange(1, arr.length - 2)];
    return @"\"\"";
}

- (void)showActivationPromptWithMessage:(NSString *)msg onActivated:(void (^)(void))onActivated {
    _onActivated = [onActivated copy];
    _pendingNotice = msg ?: @"";

    if (_modalBackdrop && _loginWebView) {
        _modalBackdrop.hidden = NO;
        [_modalBackdrop.superview bringSubviewToFront:_modalBackdrop];
        NSString *js = [NSString stringWithFormat:@"window.__onIosLoginInit && window.__onIosLoginInit(%@);", [self jsStringLiteral:_pendingNotice]];
        [_loginWebView evaluateJavaScript:js completionHandler:nil];
        return;
    }

    UIView *host = [self activeHostView];
    if (!host) return;

    _modalBackdrop = [[UIView alloc] initWithFrame:host.bounds];
    _modalBackdrop.autoresizingMask = UIViewAutoresizingFlexibleWidth | UIViewAutoresizingFlexibleHeight;
    _modalBackdrop.backgroundColor = [ROGMacroStore colorFromHex:0x07060C alpha:1.0];

    WKWebViewConfiguration *cfg = [[WKWebViewConfiguration alloc] init];
    ROGLicenseWeakProxy *proxy = [[ROGLicenseWeakProxy alloc] init];
    proxy.target = self;
    [cfg.userContentController addScriptMessageHandler:proxy name:@"iosLicense"];

    _loginWebView = [[WKWebView alloc] initWithFrame:_modalBackdrop.bounds configuration:cfg];
    _loginWebView.autoresizingMask = UIViewAutoresizingFlexibleWidth | UIViewAutoresizingFlexibleHeight;
    _loginWebView.opaque = NO;
    _loginWebView.backgroundColor = UIColor.clearColor;
    _loginWebView.scrollView.backgroundColor = UIColor.clearColor;
    _loginWebView.scrollView.bounces = NO;
    _loginWebView.navigationDelegate = self;
    [_modalBackdrop addSubview:_loginWebView];

    NSURL *htmlURL = [[NSBundle mainBundle] URLForResource:@"login_gate_ios" withExtension:@"html"];
    NSURL *resDir = [[NSBundle mainBundle] resourceURL];
    if (htmlURL && resDir) {
        [_loginWebView loadFileURL:htmlURL allowingReadAccessToURL:resDir];
    }

    [host addSubview:_modalBackdrop];
}

- (void)dismissLoginModal {
    if (_loginWebView) {
        [_loginWebView.configuration.userContentController removeScriptMessageHandlerForName:@"iosLicense"];
        _loginWebView.navigationDelegate = nil;
        [_loginWebView removeFromSuperview];
        _loginWebView = nil;
    }
    if (_modalBackdrop) {
        [_modalBackdrop removeFromSuperview];
        _modalBackdrop = nil;
    }
}

#pragma mark - WKNavigationDelegate

- (void)webView:(WKWebView *)webView didFinishNavigation:(WKNavigation *)navigation {
    if (_pendingNotice.length > 0) {
        NSString *js = [NSString stringWithFormat:@"window.__onIosLoginInit && window.__onIosLoginInit(%@);", [self jsStringLiteral:_pendingNotice]];
        [webView evaluateJavaScript:js completionHandler:nil];
    }
}

#pragma mark - WKScriptMessageHandler

- (void)userContentController:(WKUserContentController *)userContentController didReceiveScriptMessage:(WKScriptMessage *)message {
    if (![message.name isEqualToString:@"iosLicense"]) return;
    if (![message.body isKindOfClass:NSDictionary.class]) return;
    NSDictionary *body = (NSDictionary *)message.body;
    NSString *action = [body[@"action"] isKindOfClass:NSString.class] ? body[@"action"] : @"";

    if ([action isEqualToString:@"paste"]) {
        NSString *clip = UIPasteboard.generalPasteboard.string ?: @"";
        NSString *js = [NSString stringWithFormat:@"window.__onIosPaste && window.__onIosPaste(%@);", [self jsStringLiteral:clip]];
        [_loginWebView evaluateJavaScript:js completionHandler:nil];
        return;
    }

    if ([action isEqualToString:@"clear"]) {
        [self clearLicense];
        return;
    }

    if ([action isEqualToString:@"openUrl"]) {
        NSString *uStr = [body[@"url"] isKindOfClass:NSString.class] ? body[@"url"] : @"";
        NSURL *u = [NSURL URLWithString:uStr];
        if (u) [UIApplication.sharedApplication openURL:u options:@{} completionHandler:nil];
        return;
    }

    if ([action isEqualToString:@"activate"]) {
        NSString *key = [body[@"key"] isKindOfClass:NSString.class] ? body[@"key"] : @"";
        __weak typeof(self) weakSelf = self;
        [self activateWithKey:key completion:^(BOOL ok, NSString *msg) {
            __strong typeof(weakSelf) s = weakSelf;
            if (!s) return;
            NSString *js = [NSString stringWithFormat:@"window.__onIosLoginResult && window.__onIosLoginResult(%@, %@);",
                            ok ? @"true" : @"false", [s jsStringLiteral:msg]];
            [s->_loginWebView evaluateJavaScript:js completionHandler:nil];
            if (ok) {
                dispatch_after(dispatch_time(DISPATCH_TIME_NOW, (int64_t)(0.35 * NSEC_PER_SEC)), dispatch_get_main_queue(), ^{
                    [s dismissLoginModal];
                    if (s->_onActivated) s->_onActivated();
                });
            }
        }];
    }
}

@end

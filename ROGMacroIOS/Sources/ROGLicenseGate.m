#import "ROGLicenseGate.h"
#import "ROGProfileModel.h"
#import <CommonCrypto/CommonDigest.h>

static NSString *const kLicServer = @"https://pb-license-server.l41nzxgen1c3.workers.dev";
static NSString *const kLicGame = @"shootingpoint";
static NSString *const kLicPlatform = @"ios_macro";
static NSString *const kLicClient = @"ROGMacroOverlayIOS";
static NSString *const kLicVersion = @"1.2.0";

static NSString *const kPrefKey = @"rog_ios_lic_key";
static NSString *const kPrefExp = @"rog_ios_lic_exp";
static NSString *const kPrefUuid = @"rog_ios_lic_uuid";

@implementation ROGLicenseGate {
    NSTimer *_hbTimer;
    void (^_lostHandler)(NSString *);
    UIView *_modalBackdrop;
    UITextField *_tfKey;
    UILabel *_lblStatus;
    void (^_onActivated)(void);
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

- (void)activateWithKey:(NSString *)rawKey completion:(void (^)(BOOL, NSString *))completion {
    NSString *key = [[rawKey ?: @"" stringByTrimmingCharactersInSet:NSCharacterSet.whitespaceAndNewlineCharacterSet] uppercaseString];
    if (key.length < 6) {
        if (completion) completion(NO, @"กรุณากรอกคีย์ให้ครบ");
        return;
    }
    [self postPath:@"/api/v1/activate" key:key store:YES completion:^(BOOL ok, BOOL rejected, NSString *msg) {
        if (completion) completion(ok, msg);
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

- (void)showActivationPromptWithMessage:(NSString *)msg onActivated:(void (^)(void))onActivated {
    _onActivated = [onActivated copy];
    if (_modalBackdrop) {
        _lblStatus.text = msg.length > 0 ? msg : @"กรุณาใส่คีย์เพื่อเปิดใช้งาน ROG Trigger & Macro";
        _modalBackdrop.hidden = NO;
        [_modalBackdrop.superview bringSubviewToFront:_modalBackdrop];
        return;
    }

    UIView *host = [self activeHostView];
    if (!host) return;

    _modalBackdrop = [[UIView alloc] initWithFrame:host.bounds];
    _modalBackdrop.autoresizingMask = UIViewAutoresizingFlexibleWidth | UIViewAutoresizingFlexibleHeight;
    _modalBackdrop.backgroundColor = [UIColor colorWithWhite:0 alpha:0.72];

    UIView *card = [[UIView alloc] initWithFrame:CGRectMake(0, 0, 340, 230)];
    card.center = CGPointMake(CGRectGetMidX(_modalBackdrop.bounds), CGRectGetMidY(_modalBackdrop.bounds));
    card.autoresizingMask = UIViewAutoresizingFlexibleLeftMargin | UIViewAutoresizingFlexibleRightMargin | UIViewAutoresizingFlexibleTopMargin | UIViewAutoresizingFlexibleBottomMargin;
    card.backgroundColor = [ROGMacroStore colorFromHex:0x121020 alpha:0.97];
    card.layer.cornerRadius = 16;
    card.layer.borderWidth = 1.5;
    card.layer.borderColor = [ROGMacroStore colorFromHex:0xA855F7 alpha:0.85].CGColor;
    [_modalBackdrop addSubview:card];

    UILabel *title = [[UILabel alloc] initWithFrame:CGRectMake(16, 14, 308, 24)];
    title.text = @"YORUR5R5XHIGHTBLACK · iOS MACRO";
    title.textColor = UIColor.whiteColor;
    title.font = [UIFont boldSystemFontOfSize:14];
    title.textAlignment = NSTextAlignmentCenter;
    [card addSubview:title];

    _lblStatus = [[UILabel alloc] initWithFrame:CGRectMake(16, 42, 308, 36)];
    _lblStatus.text = msg.length > 0 ? msg : @"กรุณาใส่คีย์เพื่อเปิดใช้งาน ROG Trigger & Macro";
    _lblStatus.textColor = [ROGMacroStore colorFromHex:0xD8B4FE alpha:1.0];
    _lblStatus.font = [UIFont systemFontOfSize:12];
    _lblStatus.numberOfLines = 2;
    _lblStatus.textAlignment = NSTextAlignmentCenter;
    [card addSubview:_lblStatus];

    _tfKey = [[UITextField alloc] initWithFrame:CGRectMake(16, 86, 308, 40)];
    _tfKey.placeholder = @"YORU-XXXX-XXXX-XXXX";
    _tfKey.textColor = UIColor.whiteColor;
    _tfKey.backgroundColor = [ROGMacroStore colorFromHex:0x07060C alpha:1.0];
    _tfKey.layer.cornerRadius = 9;
    _tfKey.layer.borderWidth = 1;
    _tfKey.layer.borderColor = [ROGMacroStore colorFromHex:0x2D2548 alpha:1.0].CGColor;
    _tfKey.textAlignment = NSTextAlignmentCenter;
    _tfKey.autocapitalizationType = UITextAutocapitalizationTypeAllCharacters;
    _tfKey.autocorrectionType = UITextAutocorrectionTypeNo;
    [card addSubview:_tfKey];

    UIButton *btnPaste = [UIButton buttonWithType:UIButtonTypeSystem];
    btnPaste.frame = CGRectMake(16, 140, 110, 38);
    [btnPaste setTitle:@"วางคีย์" forState:UIControlStateNormal];
    [btnPaste setTitleColor:UIColor.whiteColor forState:UIControlStateNormal];
    btnPaste.backgroundColor = [ROGMacroStore colorFromHex:0x1E1936 alpha:1.0];
    btnPaste.layer.cornerRadius = 9;
    [btnPaste addTarget:self action:@selector(onPasteTap) forControlEvents:UIControlEventTouchUpInside];
    [card addSubview:btnPaste];

    UIButton *btnGo = [UIButton buttonWithType:UIButtonTypeSystem];
    btnGo.frame = CGRectMake(136, 140, 188, 38);
    [btnGo setTitle:@"ยืนยันคีย์" forState:UIControlStateNormal];
    [btnGo setTitleColor:UIColor.whiteColor forState:UIControlStateNormal];
    btnGo.titleLabel.font = [UIFont boldSystemFontOfSize:14];
    btnGo.backgroundColor = [ROGMacroStore colorFromHex:0xA855F7 alpha:1.0];
    btnGo.layer.cornerRadius = 9;
    [btnGo addTarget:self action:@selector(onActivateTap) forControlEvents:UIControlEventTouchUpInside];
    [card addSubview:btnGo];

    UILabel *foot = [[UILabel alloc] initWithFrame:CGRectMake(16, 190, 308, 22)];
    foot.text = [NSString stringWithFormat:@"HWID: %@...", [[self hwid] substringToIndex:12]];
    foot.textColor = [UIColor colorWithWhite:0.65 alpha:1.0];
    foot.font = [UIFont monospacedSystemFontOfSize:10 weight:UIFontWeightRegular];
    foot.textAlignment = NSTextAlignmentCenter;
    [card addSubview:foot];

    [host addSubview:_modalBackdrop];
}

- (void)onPasteTap {
    NSString *clip = UIPasteboard.generalPasteboard.string;
    if (clip.length > 0) _tfKey.text = clip;
}

- (void)onActivateTap {
    [_tfKey resignFirstResponder];
    _lblStatus.text = @"กำลังตรวจสอบคีย์...";
    [self activateWithKey:_tfKey.text completion:^(BOOL ok, NSString *message) {
        if (ok) {
            [self->_modalBackdrop removeFromSuperview];
            self->_modalBackdrop = nil;
            if (self->_onActivated) self->_onActivated();
        } else {
            self->_lblStatus.text = message;
            self->_lblStatus.textColor = [ROGMacroStore colorFromHex:0xFCA5A5 alpha:1.0];
        }
    }];
}

@end

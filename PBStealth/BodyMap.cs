using System.Drawing.Drawing2D;

namespace PBStealth;

/// <summary>
/// Clickable character map for the NEVER LOCK list. Replaces the checkbox grid:
/// blocked body parts are tinted red and marked with an X on the mannequin.
/// </summary>
public sealed class BodyMap : Control
{
    static readonly Color CardBg = Color.FromArgb(24, 28, 38);
    static readonly Color CardLine = Color.FromArgb(42, 51, 71);
    static readonly Color TextDim = Color.FromArgb(150, 160, 180);

    static readonly Color FillNormal = Color.FromArgb(36, 48, 71);
    static readonly Color LineNormal = Color.FromArgb(59, 74, 102);
    static readonly Color FillHover = Color.FromArgb(45, 61, 92);
    static readonly Color LineHover = Color.FromArgb(138, 180, 255);
    static readonly Color FillBlocked = Color.FromArgb(94, 38, 48);
    static readonly Color LineBlocked = Color.FromArgb(248, 113, 113);

    static readonly (string Key, float X, float Y, string Th, string En)[] Parts =
    {
        ("head", 87, 55, "ศีรษะ", "Head"),
        ("neck", 87, 88, "คอ", "Neck"),
        ("chest", 87, 135, "อก", "Chest"),
        ("pelvis", 87, 212, "เชิงกราน", "Pelvis"),
        ("upperarm", 127, 137, "ต้นแขน", "Upper arm"),
        ("forearm", 137, 201, "แขน", "Forearm"),
        ("hand", 143, 251, "มือ", "Hand"),
        ("thigh", 103, 259, "ต้นขา", "Thigh"),
        ("shin", 106, 338, "น่อง", "Shin"),
        ("foot", 116, 385, "เท้า", "Foot"),
    };

    readonly HashSet<string> _blocked = new(StringComparer.Ordinal);
    string _hover;
    float _scale = 1f, _offX, _offY;

    public event Action Changed;

    public BodyMap()
    {
        DoubleBuffered = true;
        ResizeRedraw = true;
        BackColor = Color.FromArgb(16, 19, 26);
        Cursor = Cursors.Hand;
    }

    public string Csv => string.Join(",", Parts.Where(p => _blocked.Contains(p.Key)).Select(p => p.Key));

    public void SetBlocked(string csv)
    {
        _blocked.Clear();
        (csv ?? "").Split(',', StringSplitOptions.RemoveEmptyEntries | StringSplitOptions.TrimEntries)
            .ToList().ForEach(p => _blocked.Add(p));
        Invalidate();
    }

    void UpdateLayout()
    {
        _scale = Math.Min(Width / 174f, Height / 440f);
        _offX = (Width - 174f * _scale) / 2f;
        _offY = (Height - 440f * _scale) / 2f;
    }

    static GraphicsPath Poly(params float[] xy)
    {
        var p = new GraphicsPath();
        var pts = new PointF[xy.Length / 2];
        for (int i = 0; i < pts.Length; i++) pts[i] = new PointF(xy[i * 2], xy[i * 2 + 1]);
        p.AddPolygon(pts);
        return p;
    }

    static GraphicsPath Limb(PointF a, PointF b, float width)
    {
        var p = new GraphicsPath();
        using var pen = new Pen(Color.Black, width) { StartCap = LineCap.Round, EndCap = LineCap.Round };
        p.AddLine(a, b);
        p.Widen(pen);
        return p;
    }

    static PointF Mirror(PointF p) => new(174f - p.X, p.Y);

    void DrawPart(Graphics g, string key, Color fill, Color line)
    {
        using var fillBrush = new SolidBrush(fill);
        using var linePen = new Pen(line, 1.6f) { LineJoin = LineJoin.Round };

        void Shape(GraphicsPath path)
        {
            using (path)
            {
                g.FillPath(fillBrush, path);
                g.DrawPath(linePen, path);
            }
        }
        void LimbPart(PointF a, PointF b, float w)
        {
            Shape(Limb(a, b, w));
        }

        switch (key)
        {
            case "head":
                using (var head = new GraphicsPath())
                {
                    head.AddEllipse(69, 35, 36, 42);
                    g.FillPath(fillBrush, head);
                    g.DrawPath(linePen, head);
                }
                break;
            case "neck":
                using (var neck = new GraphicsPath())
                {
                    neck.AddRectangle(new RectangleF(79, 70, 16, 30));
                    g.FillPath(fillBrush, neck);
                    g.DrawPath(linePen, neck);
                }
                break;
            case "chest":
                Shape(Poly(52, 105, 60, 95, 114, 95, 122, 105, 110, 158, 106, 194, 68, 194, 64, 158));
                break;
            case "pelvis":
                Shape(Poly(68, 188, 106, 188, 112, 218, 97, 236, 87, 231, 77, 236, 62, 218));
                break;
            case "upperarm":
                var sa = new PointF(118, 102); var ea = new PointF(134, 170);
                LimbPart(sa, ea, 15); LimbPart(Mirror(sa), Mirror(ea), 15);
                break;
            case "forearm":
                var e2 = new PointF(134, 170); var w2 = new PointF(140, 232);
                LimbPart(e2, w2, 13); LimbPart(Mirror(e2), Mirror(w2), 13);
                break;
            case "hand":
                using (var h1 = new GraphicsPath())
                {
                    h1.AddEllipse(136, 236, 15, 24);
                    g.FillPath(fillBrush, h1);
                    g.DrawPath(linePen, h1);
                }
                using (var h2 = new GraphicsPath())
                {
                    h2.AddEllipse(23, 236, 15, 24);
                    g.FillPath(fillBrush, h2);
                    g.DrawPath(linePen, h2);
                }
                break;
            case "thigh":
                var hip = new PointF(101, 218); var knee = new PointF(105, 300);
                LimbPart(hip, knee, 18); LimbPart(Mirror(hip), Mirror(knee), 18);
                break;
            case "shin":
                var kn = new PointF(105, 300); var an = new PointF(107, 376);
                LimbPart(kn, an, 13); LimbPart(Mirror(kn), Mirror(an), 13);
                break;
            case "foot":
                var a1 = new PointF(107, 378); var t1 = new PointF(125, 386);
                LimbPart(a1, t1, 11); LimbPart(Mirror(a1), Mirror(t1), 11);
                break;
        }
    }

    protected override void OnPaint(PaintEventArgs e)
    {
        base.OnPaint(e);
        UpdateLayout();
        var g = e.Graphics;
        g.SmoothingMode = SmoothingMode.AntiAlias;

        using (var card = new GraphicsPath())
        {
            card.AddArc(0, 0, 22, 22, 180, 90);
            card.AddArc(Width - 23, 0, 22, 22, 270, 90);
            card.AddArc(Width - 23, Height - 23, 22, 22, 0, 90);
            card.AddArc(0, Height - 23, 22, 22, 90, 90);
            card.CloseFigure();
            using var bg = new SolidBrush(CardBg);
            using var pen = new Pen(CardLine, 1);
            g.FillPath(bg, card);
            g.DrawPath(pen, card);
        }

        using (var capFont = new Font("Segoe UI", 6.5f))
        using (var capBrush = new SolidBrush(TextDim))
        using (var sf = new StringFormat { Alignment = StringAlignment.Center })
        {
            string cap = I18n.L("คลิกจุดเพื่อห้ามล็อค", "Click a point to never lock");
            g.DrawString(cap, capFont, capBrush, new RectangleF(4, 8, Width - 8, 14), sf);
        }

        g.TranslateTransform(_offX, _offY);
        g.ScaleTransform(_scale, _scale);

        foreach (var p in Parts)
        {
            bool blk = _blocked.Contains(p.Key);
            bool hov = _hover == p.Key;
            DrawPart(g, p.Key,
                blk ? FillBlocked : hov ? FillHover : FillNormal,
                blk ? LineBlocked : hov ? LineHover : LineNormal);
        }

        foreach (var p in Parts)
        {
            bool blk = _blocked.Contains(p.Key);
            bool hov = _hover == p.Key;
            float r = hov ? 8.5f : 6.5f;
            if (blk || hov)
            {
                using var glow = new SolidBrush(Color.FromArgb(blk ? 70 : 55, blk ? 248 : 138, blk ? 113 : 180, blk ? 113 : 255));
                g.FillEllipse(glow, p.X - r - 5, p.Y - r - 5, (r + 5) * 2, (r + 5) * 2);
            }
            using var dot = new SolidBrush(blk ? Color.FromArgb(239, 68, 68) : Color.FromArgb(59, 130, 246));
            g.FillEllipse(dot, p.X - r, p.Y - r, r * 2, r * 2);
            using var ring = new Pen(hov ? Color.White : Color.FromArgb(220, 230, 245), hov ? 2.2f : 1.4f);
            g.DrawEllipse(ring, p.X - r, p.Y - r, r * 2, r * 2);
            if (blk)
            {
                using var xp = new Pen(Color.White, 2f) { StartCap = LineCap.Round, EndCap = LineCap.Round };
                float q = r * 0.42f;
                g.DrawLine(xp, p.X - q, p.Y - q, p.X + q, p.Y + q);
                g.DrawLine(xp, p.X + q, p.Y - q, p.X - q, p.Y + q);
            }
        }

        // hover tooltip in base coordinates
        if (_hover != null)
        {
            var hp = Parts.FirstOrDefault(x => x.Key == _hover);
            if (hp.Key != null)
            {
                bool blk = _blocked.Contains(hp.Key);
                string name = I18n.L(hp.Th, hp.En);
                string state = blk ? I18n.L("ห้ามล็อค", "blocked") : I18n.L("ล็อคได้", "allowed");
                string txt = name + " · " + state;
                using var tf = new Font("Segoe UI Semibold", 7.5f);
                var sz = g.MeasureString(txt, tf);
                float bw = sz.Width + 12, bh = sz.Height + 5;
                float bx = Math.Clamp(hp.X - bw / 2, 4, 170 - bw);
                float by = hp.Y > 40 ? hp.Y - 22 : hp.Y + 18;
                using var bgb = new SolidBrush(Color.FromArgb(235, 11, 18, 32));
                using var bpen = new Pen(blk ? LineBlocked : LineHover, 1);
                using var path = new GraphicsPath();
                const float rr = 6;
                path.AddArc(bx, by, rr * 2, rr * 2, 180, 90);
                path.AddArc(bx + bw - rr * 2, by, rr * 2, rr * 2, 270, 90);
                path.AddArc(bx + bw - rr * 2, by + bh - rr * 2, rr * 2, rr * 2, 0, 90);
                path.AddArc(bx, by + bh - rr * 2, rr * 2, rr * 2, 90, 90);
                path.CloseFigure();
                g.FillPath(bgb, path);
                g.DrawPath(bpen, path);
                using var tb = new SolidBrush(Color.White);
                g.DrawString(txt, tf, tb, bx + 6, by + 2);
            }
        }

        g.ResetTransform();

        // footer summary
        using (var f = new Font("Segoe UI", 7f))
        using (var b = new SolidBrush(TextDim))
        using (var sf = new StringFormat { Alignment = StringAlignment.Center })
        {
            string foot = I18n.L($"ห้ามล็อค {_blocked.Count}/{Parts.Length} ส่วน", $"{_blocked.Count}/{Parts.Length} parts blocked");
            g.DrawString(foot, f, b, new RectangleF(4, Height - 22, Width - 8, 16), sf);
        }
    }

    static bool Hit(PointF basePt, (string Key, float X, float Y, string Th, string En) p) =>
        MathF.Pow(basePt.X - p.X, 2) + MathF.Pow(basePt.Y - p.Y, 2) <= 14f * 14f;

    PointF ToBase(int x, int y)
    {
        UpdateLayout();
        return new PointF((x - _offX) / _scale, (y - _offY) / _scale);
    }

    protected override void OnMouseMove(MouseEventArgs e)
    {
        base.OnMouseMove(e);
        var pt = ToBase(e.X, e.Y);
        string hit = null;
        foreach (var p in Parts)
            if (Hit(pt, p)) { hit = p.Key; break; }
        if (hit != _hover)
        {
            _hover = hit;
            Invalidate();
        }
    }

    protected override void OnMouseLeave(EventArgs e)
    {
        base.OnMouseLeave(e);
        if (_hover != null) { _hover = null; Invalidate(); }
    }

    protected override void OnMouseDown(MouseEventArgs e)
    {
        base.OnMouseDown(e);
        if (e.Button != MouseButtons.Left) return;
        var pt = ToBase(e.X, e.Y);
        foreach (var p in Parts)
        {
            if (!Hit(pt, p)) continue;
            if (!_blocked.Remove(p.Key)) _blocked.Add(p.Key);
            Invalidate();
            Changed?.Invoke();
            return;
        }
    }
}

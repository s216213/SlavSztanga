use super::*;

pub(super) struct Page {
    pub(super) ops: String,
    pub(super) used_regular: HashMap<u16, char>,
    pub(super) used_bold: HashMap<u16, char>,
}

impl Page {
    pub(super) fn new() -> Page {
        Page {
            ops: String::new(),
            used_regular: HashMap::new(),
            used_bold: HashMap::new(),
        }
    }
    pub(super) fn fill(&mut self, c: (f64, f64, f64)) {
        self.ops
            .push_str(&format!("{:.3} {:.3} {:.3} rg\n", c.0, c.1, c.2));
    }
    pub(super) fn stroke(&mut self, c: (f64, f64, f64)) {
        self.ops
            .push_str(&format!("{:.3} {:.3} {:.3} RG\n", c.0, c.1, c.2));
    }
    pub(super) fn rect(&mut self, x: f64, y: f64, w: f64, h: f64, c: (f64, f64, f64)) {
        self.fill(c);
        self.ops
            .push_str(&format!("{x:.1} {y:.1} {w:.1} {h:.1} re f\n"));
    }
    pub(super) fn rounded(&mut self, x: f64, y: f64, w: f64, h: f64, r: f64, c: (f64, f64, f64)) {
        let k = 0.5523 * r;
        self.fill(c);
        self.ops.push_str(&format!(
            "{:.1} {:.1} m {:.1} {:.1} l {:.1} {:.1} {:.1} {:.1} {:.1} {:.1} c \
             {:.1} {:.1} l {:.1} {:.1} {:.1} {:.1} {:.1} {:.1} c \
             {:.1} {:.1} l {:.1} {:.1} {:.1} {:.1} {:.1} {:.1} c \
             {:.1} {:.1} l {:.1} {:.1} {:.1} {:.1} {:.1} {:.1} c f\n",
            x + r,
            y,
            x + w - r,
            y,
            x + w - r + k,
            y,
            x + w,
            y + r - k,
            x + w,
            y + r,
            x + w,
            y + h - r,
            x + w,
            y + h - r + k,
            x + w - r + k,
            y + h,
            x + w - r,
            y + h,
            x + r,
            y + h,
            x + r - k,
            y + h,
            x,
            y + h - r + k,
            x,
            y + h - r,
            x,
            y + r,
            x,
            y + r - k,
            x + r - k,
            y,
            x + r,
            y,
        ));
    }
    pub(super) fn line(
        &mut self,
        x1: f64,
        y1: f64,
        x2: f64,
        y2: f64,
        width: f64,
        c: (f64, f64, f64),
    ) {
        self.stroke(c);
        self.ops.push_str(&format!(
            "{width:.1} w 1 J {x1:.1} {y1:.1} m {x2:.1} {y2:.1} l S\n"
        ));
    }
    pub(super) fn circle(&mut self, cx: f64, cy: f64, r: f64, c: (f64, f64, f64)) {
        let k = 0.5523 * r;
        self.fill(c);
        self.ops.push_str(&format!(
            "{:.1} {:.1} m {:.1} {:.1} {:.1} {:.1} {:.1} {:.1} c {:.1} {:.1} {:.1} {:.1} {:.1} {:.1} c \
             {:.1} {:.1} {:.1} {:.1} {:.1} {:.1} c {:.1} {:.1} {:.1} {:.1} {:.1} {:.1} c f\n",
            cx + r,
            cy,
            cx + r,
            cy + k,
            cx + k,
            cy + r,
            cx,
            cy + r,
            cx - k,
            cy + r,
            cx - r,
            cy + k,
            cx - r,
            cy,
            cx - r,
            cy - k,
            cx - k,
            cy - r,
            cx,
            cy - r,
            cx + k,
            cy - r,
            cx + r,
            cy - k,
            cx + r,
            cy,
        ));
    }
    #[allow(clippy::too_many_arguments)]
    pub(super) fn text(
        &mut self,
        font: &Font,
        bold: bool,
        x: f64,
        y: f64,
        size: f64,
        c: (f64, f64, f64),
        value: &str,
    ) {
        let used = if bold {
            &mut self.used_bold
        } else {
            &mut self.used_regular
        };
        for ch in value.chars() {
            used.insert(font.gid(ch), ch);
        }
        self.fill(c);
        self.ops.push_str(&format!(
            "BT /{} {size:.1} Tf {x:.1} {y:.1} Td <{}> Tj ET\n",
            if bold { "FB" } else { "FR" },
            font.hex(value)
        ));
    }
    #[allow(clippy::too_many_arguments)]
    pub(super) fn text_right(
        &mut self,
        font: &Font,
        bold: bool,
        x_right: f64,
        y: f64,
        size: f64,
        c: (f64, f64, f64),
        value: &str,
    ) {
        let x = x_right - font.text_width(value, size);
        self.text(font, bold, x, y, size, c, value);
    }
    #[allow(clippy::too_many_arguments)]
    pub(super) fn text_center(
        &mut self,
        font: &Font,
        bold: bool,
        cx: f64,
        y: f64,
        size: f64,
        c: (f64, f64, f64),
        value: &str,
    ) {
        let x = cx - font.text_width(value, size) / 2.0;
        self.text(font, bold, x, y, size, c, value);
    }
}

pub(super) fn truncate(font: &Font, value: &str, size: f64, max_width: f64) -> String {
    if font.text_width(value, size) <= max_width {
        return value.to_string();
    }
    let mut out = String::new();
    for ch in value.chars() {
        if font.text_width(&format!("{out}{ch}…"), size) > max_width {
            break;
        }
        out.push(ch);
    }
    format!("{out}…")
}

pub(super) fn section_title(page: &mut Page, bold: &Font, y: f64, title: &str) {
    page.rect(MARGIN, y - 2.0, 4.0, 15.0, LIME);
    page.text(bold, true, MARGIN + 11.0, y, 12.5, INK, title);
}

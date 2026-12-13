"""Optional contact sheet. Use check.py --sheet to verify the sources first."""
from PIL import Image, ImageDraw, ImageFont


def render(pixels, sizes, path):
    navy, text, muted, teal = "#112638", "#152F43", "#425D70", "#00675D"
    page = Image.new("RGB", (1576, 1596), "#EDF2F5")
    draw = ImageDraw.Draw(page)

    def font(size, bold=False):
        try:
            return ImageFont.truetype("seguisb.ttf" if bold else "segoeui.ttf", size)
        except OSError:
            return ImageFont.load_default(size=size)

    def label(x, y, value, size=17, color=text, bold=False, anchor="lm"):
        draw.text((x, y), value, font=font(size, bold), fill=color, anchor=anchor)

    def heading(y, title, detail):
        label(34, y, title, 22, text, True)
        label(1542, y, detail, 17, muted, anchor="rm")

    def tile(column, top, height, number, caption, zoom=1, excluded=False):
        x = 33 + 253 * column
        fill = "#FFF3DF" if excluded else "#FFFFFF"
        draw.rounded_rectangle((x, top, x+244, top+height-1), radius=7, fill=fill)
        size = sizes.get(number, (195, 94))
        art = Image.frombytes("RGBA", size, pixels[number])
        if zoom > 1:
            art = art.resize((size[0]*zoom, size[1]*zoom), Image.Resampling.NEAREST)
        page.paste(art, (x+(244-art.width)//2, top+(height-34-art.height)//2), art)
        label(x+12, top+height-20, str(number), 17, text, True)
        caption_size = 16 if draw.textlength(caption, font=font(16)) <= 161 else 14
        label(x+232, top+height-20, caption, caption_size, "#974312" if excluded else muted, anchor="rm")

    draw.rectangle((0, 0, page.width, 91), fill=navy)
    label(34, 32, "Sony Ericsson K770   /   Call artwork", 29, "#FFFFFF", True)
    label(34, 66, "R8BC004 MAIN     •     Bank IDs beneath each image     •     Native pixels except the enlarged status icons", 17, "#C6D9E5")
    label(1542, 45, "39 RECORDS     /     4 SEQUENCES", 17, "#88DFCE", True, "rm")
    heading(121, "Ongoing call", "62235 and 58859 have identical pixels. The background is solid #DEDBDE.")
    for col, (number, title) in enumerate([
        (62233, "Phone  240×196"), (62235, "Headset  240×196"),
        (62245, "Speaker  240×194"), (62246, "Speaker + mute  240×194"),
        (62247, "Mute  240×194"), (62234, "Background  240×266"),
    ]):
        tile(col, 146, 312, number, title)

    heading(490, "Status icons   /   3×", "Dimensions refer to the original records.")
    for col, (number, title) in enumerate([
        (60881, "Off hook  20×20"), (60883, "On hook  20×20"), (60882, "Speaker  26×24"),
        (62250, "Muted  26×24"), (62244, "Speaker  25×25"),
    ]):
        tile(col, 515, 122, number, title, zoom=3)
    label(1314, 546, "Animation key", 18, teal, True)
    label(1314, 578, "Read left to right.", 17)
    label(1314, 604, "Timing field   300", 17)

    for row, (title, first, count) in enumerate([
        ("Incoming", 60308, 5), ("Outgoing", 60889, 5),
        ("Incoming with headset", 62236, 6), ("Outgoing with headset", 62251, 6),
    ]):
        top = 668 + row*183
        heading(top, title, f"{count} frames     /     195×94 px")
        for col in range(count):
            tile(col, top+23, 137, first+col, f"Frame {col:02d}")
        if row == 0:
            label(1314, top+65, "Outgoing frame 05", 17, "#974312", True)
            label(1314, top+92, "The bank includes 60894.", 16)
            label(1314, top+116, "The sequence ends at 60893.", 16)
        if row == 1:
            tile(5, top+23, 137, 60894, "Outside sequence", excluded=True)

    heading(1400, "Video call variants", "Static artwork     /     195×94 px")
    for col, (number, title) in enumerate([
        (62249, "Incoming"), (62248, "Outgoing"),
        (62242, "Incoming headset"), (62257, "Outgoing headset"),
    ]):
        tile(col, 1424, 137, number, title)
    label(1064, 1460, "Evidence limits", 18, teal, True)
    label(1064, 1491, "The frame tables establish order and count.", 17)
    label(1064, 1517, "Timing units, repeat behavior and screen placement", 17)
    label(1064, 1543, "remain unverified on hardware.", 17)
    path.parent.mkdir(parents=True, exist_ok=True)
    page.save(path)
    print(f"Wrote {path}")

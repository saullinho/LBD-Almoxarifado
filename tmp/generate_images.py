import os
import sys
import json
import math
from PIL import Image, ImageDraw, ImageFont

def draw_coiled_cable(draw, center, r, color, secondary_color, bg_color):
    cx, cy = center
    # Draw coiled concentric circles
    for i in range(3):
        cur_r = r - i * 15
        if cur_r > 10:
            draw.ellipse([cx - cur_r, cy - cur_r, cx + cur_r, cy + cur_r], outline=color, width=4)
    # Connector heads
    draw.rectangle([cx - 40, cy - 10, cx - 10, cy + 10], fill=secondary_color, outline="#0f172a", width=2)
    draw.rectangle([cx + 10, cy - 10, cx + 40, cy + 10], fill=secondary_color, outline="#0f172a", width=2)
    # Cable tail linking
    draw.line([cx - 10, cy, cx + 10, cy], fill=color, width=3)

def draw_wrench(draw, center, size, bg_color):
    cx, cy = center
    # Diagonal body
    draw.line([cx - 50, cy + 50, cx + 50, cy - 50], fill="#94a3b8", width=14)
    draw.line([cx - 50, cy + 50, cx + 50, cy - 50], fill="#ea580c", width=4)
    
    # Ring end (closed)
    draw.ellipse([cx - 65, cy + 35, cx - 35, cy + 65], fill="#cbd5e1", outline="#ea580c", width=2)
    draw.ellipse([cx - 57, cy + 43, cx - 43, cy + 57], fill=bg_color)
    
    # Open end (jaw)
    draw.ellipse([cx + 35, cy - 65, cx + 65, cy - 35], fill="#cbd5e1", outline="#ea580c", width=2)
    # Cutout jaw polygon to match background
    draw.polygon([
        (cx + 42, cy - 58),
        (cx + 68, cy - 32),
        (cx + 75, cy - 45),
        (cx + 45, cy - 75)
    ], fill=bg_color)

def draw_flight_case(draw, center, bg_color):
    cx, cy = center
    # Isometric 3D projection box
    # Front face
    draw.rectangle([cx - 60, cy - 20, cx + 60, cy + 60], fill="#f1f5f9", outline="#7c3aed", width=3)
    # Top face (isometric squashed)
    draw.polygon([
        (cx - 60, cy - 20),
        (cx - 20, cy - 50),
        (cx + 100, cy - 50),
        (cx + 60, cy - 20)
    ], fill="#e2e8f0", outline="#7c3aed", width=3)
    # Right face
    draw.polygon([
        (cx + 60, cy - 20),
        (cx + 100, cy - 50),
        (cx + 100, cy + 30),
        (cx + 60, cy + 60)
    ], fill="#cbd5e1", outline="#7c3aed", width=3)

    # Steel ball corners
    for x, y in [(cx - 60, cy - 20), (cx + 60, cy - 20), (cx - 60, cy + 60), (cx + 60, cy + 60), (cx + 100, cy - 50), (cx + 100, cy + 30)]:
        draw.ellipse([x - 8, y - 8, x + 8, y + 8], fill="#94a3b8", outline="#0f172a", width=1)
    
    # Industrial Latches & Handle
    draw.rectangle([cx - 10, cy + 10, cx + 10, cy + 30], fill="#94a3b8", outline="#0f172a")
    draw.line([cx - 5, cy + 20, cx + 5, cy + 20], fill="#0f172a", width=2)
    
    # Handle on top
    draw.line([cx + 10, cy - 35, cx + 30, cy - 35], fill="#0f172a", width=5)

def draw_truss_segment(draw, center, bg_color):
    cx, cy = center
    # Horizontal box truss section
    # Main rails
    draw.line([cx - 80, cy - 40, cx + 80, cy - 40], fill="#475569", width=6)
    draw.line([cx - 80, cy + 40, cx + 80, cy + 40], fill="#475569", width=6)
    
    # Cross braces
    draw.line([cx - 80, cy - 40, cx + 80, cy + 40], fill="#94a3b8", width=3)
    draw.line([cx - 80, cy + 40, cx + 80, cy - 40], fill="#94a3b8", width=3)
    
    # Vertical couplers / lines
    for x in [-80, -40, 0, 40, 80]:
        draw.line([x + cx, cy - 40, x + cx, cy + 40], fill="#475569", width=3)
        draw.ellipse([x + cx - 6, cy - 46, x + cx + 6, cy - 34], fill="#f59e0b", outline="#0f172a")
        draw.ellipse([x + cx - 6, cy + 34, x + cx + 6, cy + 46], fill="#f59e0b", outline="#0f172a")

def draw_chain_hoist(draw, center, bg_color):
    cx, cy = center
    # Circular hoist body
    draw.ellipse([cx - 40, cy - 50, cx + 40, cy + 10], fill="#f8fafc", outline="#e11d48", width=4)
    # Heavy chains hanging
    draw.line([cx - 15, cy + 10, cx - 15, cy + 80], fill="#78350f", width=4)
    draw.line([cx + 15, cy + 10, cx + 15, cy + 80], fill="#78350f", width=4)
    # Hooks
    # Top hook
    draw.arc([cx - 10, cy - 75, cx + 10, cy - 50], start=0, end=270, fill="#78350f", width=4)
    # Bottom hook
    draw.arc([cx - 15, cy + 70, cx + 15, cy + 95], start=90, end=360, fill="#e11d48", width=5)

def draw_electronic_device(draw, center, bg_color):
    cx, cy = center
    # Rack unit border
    draw.rectangle([cx - 90, cy - 50, cx + 90, cy + 50], fill="#f8fafc", outline="#059669", width=4)
    
    # Screen / Display
    draw.rectangle([cx - 70, cy - 35, cx + 10, cy + 10], fill="#022c22", outline="#059669")
    # Waveform / grid in screen
    for x in range(cx - 70, cx + 10, 10):
        draw.line([x, cy - 35, x, cy + 10], fill="#064e3b", width=1)
    for y in range(cy - 35, cy + 10, 10):
        draw.line([cx - 70, y, cx + 10, y], fill="#064e3b", width=1)
    
    # Plot neon signal
    points = []
    for i in range(80):
        px = cx - 70 + i
        py = cy - 12 + int(15 * math.sin(i * 0.15))
        points.append((px, py))
    draw.line(points, fill="#10b981", width=2)
    
    # Glowing LEDs & Knobs
    draw.ellipse([cx + 30, cy - 30, cx + 45, cy - 15], fill="#cbd5e1", outline="#db2777", width=2)
    draw.line([cx + 37, cy - 22, cx + 37 + 6, cy - 22 - 6], fill="#0f172a", width=2) # knob notch
    
    draw.ellipse([cx + 60, cy - 30, cx + 75, cy - 15], fill="#cbd5e1", outline="#db2777", width=2)
    draw.line([cx + 67, cy - 22, cx + 67 + 6, cy - 22], fill="#0f172a", width=2)
    
    # Tiny LED lights
    draw.ellipse([cx + 35, cy + 20, cx + 43, cy + 28], fill="#ef4444") # Red error
    draw.ellipse([cx + 55, cy + 20, cx + 63, cy + 28], fill="#10b981") # Green ok
    draw.ellipse([cx + 75, cy + 20, cx + 83, cy + 28], fill="#eab308") # Yellow sync

def draw_generic(draw, center, bg_color):
    cx, cy = center
    # Stylized globe/target pattern
    for r in [60, 40, 20]:
        draw.ellipse([cx - r, cy - r, cx + r, cy + r], outline="#94a3b8", width=2)
    draw.line([cx - 70, cy, cx + 70, cy], fill="#475569", width=1)
    draw.line([cx, cy - 70, cx, cy + 70], fill="#475569", width=1)

def main():
    print("Initializing image generation script...")
    json_path = 'app/src/main/assets/lbd_data.json'
    out_dir = 'app/src/main/assets/item_images'
    
    if not os.path.exists(json_path):
        print(f"Error: Could not find {json_path}")
        sys.exit(1)
        
    os.makedirs(out_dir, exist_ok=True)
    
    with open(json_path, 'r', encoding='utf-8') as f:
        data = json.load(f)
        
    itens_list = data.get('itens', [])
    print(f"Loaded {len(itens_list)} items from JSON file.")
    
    # Find all unique images referenced
    referenced_images = {}
    for item in itens_list:
        img_field = item.get('imagem_arquivo')
        if img_field and img_field.startswith('item_images/'):
            filename = img_field.replace('item_images/', '')
            referenced_images[filename] = item
            
    print(f"Found {len(referenced_images)} unique referenced image filenames to generate.")
    
    # Load fonts
    font_bold_path = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
    font_reg_path = "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"
    
    try:
        font_bold = ImageFont.truetype(font_bold_path, 22)
        font_reg = ImageFont.truetype(font_reg_path, 13)
        font_small = ImageFont.truetype(font_reg_path, 11)
        print("Successfully loaded TrueType DejaVu fonts.")
    except Exception as e:
        print(f"Warning: Failed to load TrueType fonts, falling back to default. Error: {e}")
        font_bold = ImageFont.load_default()
        font_reg = ImageFont.load_default()
        font_small = ImageFont.load_default()
        
    # Generate each image
    generated_count = 0
    for filename, item in sorted(referenced_images.items()):
        item_id = item.get('id', 'N/A').upper()
        desc = item.get('descricao', '').strip()
        mfg = item.get('fabricante', 'Genérico').strip()
        
        # Categorize
        desc_lower = desc.lower()
        if any(kw in desc_lower for kw in ['cabo', 'extens', 'multicabo', 'powercon', 'hdmi', 'dvi', 'sdi', 'bnc', 'rede', 'ethernet', 'patch']):
            category = "cabo"
        elif any(kw in desc_lower for kw in ['chave', 'martelo', 'alicate', 'ferramenta', 'nivel', 'trena', 'estilete', 'nivelador']):
            category = "ferramenta"
        elif any(kw in desc_lower for kw in ['case', 'maleta', 'caixa', 'bolsa', 'bau', 'baú']):
            category = "case"
        elif any(kw in desc_lower for kw in ['truss', 'acoplamento', 'cupilha', 'emenda', 'base', 'torre', 'pino', 'pé', 'suporte', 'gancho', 'manilha', 'trava', 'parafuso', 'porca', 'barra']):
            category = "hardware"
        elif any(kw in desc_lower for kw in ['talha', 'guincho', 'cinta', 'catraca', 'amarração', 'corda']):
            category = "rigging"
        elif any(kw in desc_lower for kw in ['switch', 'camera', 'switcher', 'controladora', 'intercom', 'headset', 'tv', 'monitor', 'receptor', 'transmissor', 'splitter', 'conversor', 'pdu', 'filtro', 'audio']):
            category = "dispositivo"
        else:
            category = "outros"
            
        # Design parameters based on category: Solid white background with rich colored accents and dark schematic outlines
        bg_color = "#ffffff" # Absolute pure white background to prevent any transparency or dark overlap confusion
        border_color = "#f1f5f9" # Light subtle gridlines
        
        if category == "cabo":
            primary_line = "#0284c7"   # Ocean Blue
            secondary_line = "#4f46e5" # Indigo
            accent_tag = "CABO / CONECTORES"
        elif category == "ferramenta":
            primary_line = "#ea580c"   # Vibrant Orange
            secondary_line = "#ca8a04" # Gold Amber
            accent_tag = "FERRAMENTAS"
        elif category == "case":
            primary_line = "#7c3aed"   # Deep Purple
            secondary_line = "#475569" # Slate Steel
            accent_tag = "CASE / BAÚ"
        elif category == "hardware":
            primary_line = "#334155"   # Dark Charcoal Slate
            secondary_line = "#d97706" # Warm Gold
            accent_tag = "HARDWARE / TRUSS"
        elif category == "rigging":
            primary_line = "#e11d48"   # Vivid Rose Red
            secondary_line = "#b45309" # Amber Brown
            accent_tag = "RIGGING / IÇAMENTO"
        elif category == "dispositivo":
            primary_line = "#059669"   # Rich Emerald Green
            secondary_line = "#db2777" # Deep Pink
            accent_tag = "DISPOSITIVO ELETRÔNICO"
        else:
            primary_line = "#1e293b"   # Dark Slate
            secondary_line = "#64748b" # Classic Gray
            accent_tag = "ACESSÓRIO / OUTROS"
            
        # Create image with solid white background
        img = Image.new("RGB", (400, 400), bg_color)
        draw = ImageDraw.Draw(img)
        
        # 1. Subtle decorative background grid lines (Technical Blueprint Style but light)
        for i in range(40, 400, 40):
            draw.line([i, 0, i, 400], fill=border_color, width=1)
            draw.line([0, i, 400, i], fill=border_color, width=1)
            
        # Outer border
        draw.rectangle([10, 10, 390, 390], outline=primary_line, width=2)
        
        # 2. Draw central illustrative schematic glyph with bg_color support
        center = (200, 160)
        if category == "cabo":
            draw_coiled_cable(draw, center, 65, primary_line, secondary_line, bg_color)
        elif category == "ferramenta":
            draw_wrench(draw, center, 60, bg_color)
        elif category == "case":
            draw_flight_case(draw, center, bg_color)
        elif category == "hardware":
            draw_truss_segment(draw, center, bg_color)
        elif category == "rigging":
            draw_chain_hoist(draw, center, bg_color)
        elif category == "dispositivo":
            draw_electronic_device(draw, center, bg_color)
        else:
            draw_generic(draw, center, bg_color)
            
        # 3. Label Details Banner at the bottom (Light theme)
        # Soft gray banner backplate
        draw.rectangle([11, 300, 389, 389], fill="#f8fafc")
        draw.line([11, 300, 389, 300], fill=primary_line, width=2)
        
        # Draw Item ID
        draw.text((20, 310), item_id, fill=primary_line, font=font_bold)
        
        # Draw Category Tag (Top Right of banner)
        draw.text((230, 312), accent_tag, fill=secondary_line, font=font_small)
        
        # Draw Truncated Description in clean dark color
        max_desc_len = 45
        short_desc = desc
        if len(short_desc) > max_desc_len:
            short_desc = short_desc[:max_desc_len-3] + "..."
            
        draw.text((20, 345), short_desc, fill="#0f172a", font=font_reg)
        
        # Draw Manufacturer (MFG) in slate gray text
        draw.text((20, 368), f"Fabricante: {mfg}", fill="#475569", font=font_small)
        
        # Save image
        save_path = os.path.join(out_dir, filename)
        img.save(save_path, "PNG")
        generated_count += 1
        
        # Periodic output
        if generated_count % 30 == 0 or generated_count == len(referenced_images):
            print(f"Generated {generated_count} of {len(referenced_images)} images...")
            
    print(f"Finished. Successfully generated {generated_count} premium custom light-themed diagrams in {out_dir}.")

if __name__ == "__main__":
    main()

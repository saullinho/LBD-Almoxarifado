import os
import re
import math
import io
import fitz  # PyMuPDF
from PIL import Image
from reportlab.lib.pagesizes import A4
from reportlab.pdfgen import canvas
from reportlab.lib.utils import ImageReader

def extract_and_organize_pdf():
    input_pdf = "Relatorio_Conferencia_Unificado.pdf"
    output_pdf = "Relatorio_Grid_Fotos_Organizado.pdf"
    
    if not os.path.exists(input_pdf):
        print(f"Error: Input file '{input_pdf}' not found.")
        return
        
    print(f"Reading {input_pdf}...")
    doc = fitz.open(input_pdf)
    total_input_pages = len(doc)
    print(f"Total pages in input PDF: {total_input_pages}")
    
    items = []
    
    current_case = "UNKNOWN"
    current_label = ""
    current_desc = ""
    current_obs = ""
    
    # 1. Extraction phase
    for page_num in range(total_input_pages):
        page = doc[page_num]
        
        # Get text blocks with coordinates
        text_blocks = page.get_text("blocks")
        
        # Get image info with coordinates and xref
        image_infos = page.get_image_info(xrefs=True)
        
        # Combine text and images to sort by vertical reading order (top to bottom)
        flow_elements = []
        
        for tb in text_blocks:
            x0, y0, x1, y1, text, block_no, block_type = tb
            text_str = text.strip()
            if text_str:
                flow_elements.append({
                    "type": "text",
                    "rect": fitz.Rect(x0, y0, x1, y1),
                    "content": text_str
                })
                
        for info in image_infos:
            xref = info.get("xref", 0)
            if xref > 0:
                bbox = info["bbox"]
                flow_elements.append({
                    "type": "image",
                    "rect": fitz.Rect(bbox),
                    "xref": xref
                })
                
        # Sort flow elements top-to-bottom, left-to-right
        flow_elements.sort(key=lambda e: (e["rect"].y0, e["rect"].x0))
        
        # Parse the elements sequentially
        for elem in flow_elements:
            if elem["type"] == "text":
                text = elem["content"]
                
                # Match Case (e.g. "CASE: ESL6A")
                case_match = re.search(r"CASE:\s*([\w\d]+)", text, re.IGNORECASE)
                if case_match:
                    current_case = case_match.group(1).strip()
                    
                # Match Etiqueta
                label_match = re.search(r"ETIQUETA:\s*([\w\d-]+)", text, re.IGNORECASE)
                if label_match:
                    current_label = label_match.group(1).strip()
                    
                # Match Description
                desc_match = re.search(r"(?:Descricao|Descrição):\s*(.*)", text, re.IGNORECASE)
                if desc_match:
                    current_desc = desc_match.group(1).strip()
                    
                # Match Observation
                obs_match = re.search(r"(?:Obs|Observacao|Observação):\s*(.*)", text, re.IGNORECASE)
                if obs_match:
                    current_obs = obs_match.group(1).strip()
                    
            elif elem["type"] == "image":
                xref = elem["xref"]
                
                # Extract image bytes
                base_image = doc.extract_image(xref)
                image_bytes = base_image["image"]
                image_ext = base_image["ext"]
                
                items.append({
                    "case": current_case,
                    "label": current_label if current_label else "S/N",
                    "desc": current_desc if current_desc else "",
                    "obs": current_obs if current_obs else "",
                    "image_bytes": image_bytes,
                    "ext": image_ext,
                    "xref": xref
                })
                
                # Reset metadata for the next item, preserving CASE
                current_label = ""
                current_desc = ""
                current_obs = ""
                
    total_extracted_photos = len(items)
    print(f"Extracted {total_extracted_photos} items/photos from the PDF.")
    
    # 2. Grouping phase
    grouped_cases = {}
    for item in items:
        case_name = item["case"]
        if case_name not in grouped_cases:
            grouped_cases[case_name] = []
        grouped_cases[case_name].append(item)
        
    print(f"Grouped items into {len(grouped_cases)} cases: {list(grouped_cases.keys())}")
    for c_name, c_items in grouped_cases.items():
        print(f"  - Case {c_name}: {len(c_items)} photos")
        
    # 3. Layout and generation phase (ReportLab)
    width, height = A4  # 595.27 x 841.89 points
    margin = 28.35      # 1 cm in points (1 cm = 28.35 pt)
    
    usable_width = width - 2 * margin
    usable_height = height - 2 * margin
    
    cols = 4
    rows = 8
    col_width = usable_width / cols
    row_height = usable_height / rows
    
    c = canvas.Canvas(output_pdf, pagesize=A4)
    total_pages_generated = 0
    total_photos_placed = 0
    
    for case_name, case_items in grouped_cases.items():
        num_items = len(case_items)
        items_per_page = cols * rows  # 32
        num_pages_for_case = math.ceil(num_items / items_per_page)
        
        for p_idx in range(num_pages_for_case):
            total_pages_generated += 1
            start_item_idx = p_idx * items_per_page
            end_item_idx = min(start_item_idx + items_per_page, num_items)
            page_items = case_items[start_item_idx:end_item_idx]
            
            # Draw Header in the top margin space (Y around 825)
            c.setFont("Helvetica-Bold", 8)
            c.setFillColorRGB(37/255, 99/255, 235/255) # Modern Blue
            c.drawString(margin, height - 18, f"RELATÓRIO DE EVIDÊNCIAS FOTOGRÁFICAS  |  CASE: {case_name}")
            c.setFont("Helvetica", 8)
            c.setFillColorRGB(100/255, 100/255, 100/255)
            c.drawRightString(width - margin, height - 18, f"Página {p_idx + 1} de {num_pages_for_case}")
            
            # Draw an elegant header divider line
            c.setLineWidth(0.5)
            c.setStrokeColorRGB(200/255, 200/255, 200/255)
            c.line(margin, height - 22, width - margin, height - 22)
            
            # Draw items in the grid
            for idx, item in enumerate(page_items):
                # Grid cell position
                r_idx = idx // cols  # row index 0 to 7
                c_idx = idx % cols   # column index 0 to 3
                
                # Cell bounding box
                cell_x = margin + c_idx * col_width
                cell_y = height - margin - (r_idx + 1) * row_height
                
                # Draw subtle grey borders for grid cells (frontend-design aesthetic)
                c.setLineWidth(0.3)
                c.setStrokeColorRGB(220/255, 220/255, 220/255)
                c.rect(cell_x, cell_y, col_width, row_height)
                
                # Content padding
                padding = 4.0
                content_x = cell_x + padding
                content_y = cell_y + padding
                content_w = col_width - 2 * padding
                content_h = row_height - 2 * padding
                
                # Text area reservation at bottom of cell
                text_height = 20.0
                img_max_w = content_w
                img_max_h = content_h - text_height - 2.0
                
                # Load image using PIL to read image bytes directly
                img_bytes = item["image_bytes"]
                pil_img = Image.open(io.BytesIO(img_bytes))
                
                # Calculate scale keeping aspect ratio
                img_w, img_h = pil_img.size
                ratio = img_w / img_h
                
                if img_max_w / ratio <= img_max_h:
                    target_w = img_max_w
                    target_h = img_max_w / ratio
                else:
                    target_h = img_max_h
                    target_w = img_max_h * ratio
                    
                # Center image in the image sub-area
                img_draw_x = content_x + (img_max_w - target_w) / 2
                img_draw_y = content_y + text_height + 2.0 + (img_max_h - target_h) / 2
                
                # Draw image using ImageReader to avoid writing to disk
                img_reader = ImageReader(pil_img)
                c.drawImage(img_reader, img_draw_x, img_draw_y, width=target_w, height=target_h)
                
                # Draw small metadata text below photo
                c.setFont("Helvetica-Bold", 6)
                c.setFillColorRGB(40/255, 40/255, 40/255)
                
                label_text = f"ETQ: {item['label']}"
                # Truncate label if it exceeds cell width
                if c.stringWidth(label_text, "Helvetica-Bold", 6) > content_w:
                    label_text = label_text[:15] + "..."
                c.drawString(content_x, content_y + 12, label_text)
                
                c.setFont("Helvetica", 5.5)
                c.setFillColorRGB(120/255, 120/255, 120/255)
                
                obs_text = item["obs"]
                if not obs_text:
                    obs_text = item["desc"][:25] if item["desc"] else ""
                
                # Truncate observation/description to fit perfectly inside the cell
                truncated_obs = obs_text
                while c.stringWidth(truncated_obs, "Helvetica", 5.5) > content_w and len(truncated_obs) > 3:
                    truncated_obs = truncated_obs[:-1]
                if len(truncated_obs) < len(obs_text):
                    truncated_obs += "..."
                    
                c.drawString(content_x, content_y + 4, truncated_obs)
                total_photos_placed += 1
                
            c.showPage()
            
    c.save()
    print("New organized grid PDF generated successfully!")
    
    # Validation report
    print("\n" + "="*40)
    print("           RELATÓRIO DE PROCESSAMENTO           ")
    print("="*40)
    print(f"Total de Cases Encontrados: {len(grouped_cases)}")
    print(f"Total de Fotos Extraídas: {total_extracted_photos}")
    print(f"Total de Fotos Colocadas: {total_photos_placed}")
    print(f"Total de Páginas Geradas: {total_pages_generated}")
    if total_extracted_photos == total_photos_placed:
        print("Validação: SUCESSO! Todas as fotos foram incluídas sem omissões.")
    else:
        print(f"Validação: ATENÇÃO! Diferença de {total_extracted_photos - total_photos_placed} fotos!")
    print("="*40)

if __name__ == "__main__":
    extract_and_organize_pdf()

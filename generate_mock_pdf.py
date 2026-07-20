import os
import random
from PIL import Image, ImageDraw, ImageFont
from reportlab.lib.pagesizes import A4
from reportlab.pdfgen import canvas

def create_placeholder_image(filename, text, color):
    # Create a 300x220 image with a solid color and text
    img = Image.new('RGB', (300, 220), color=color)
    d = ImageDraw.Draw(img)
    # Draw simple text overlay
    d.text((20, 20), f"Item {text}", fill=(255, 255, 255))
    d.rectangle([(10, 10), (290, 210)], outline=(255, 255, 255), width=2)
    img.save(filename, 'JPEG')

def generate_mock_pdf():
    pdf_filename = "Relatorio_Conferencia_Unificado.pdf"
    print(f"Generating mock PDF: {pdf_filename}...")
    
    # Setup page parameters
    width, height = A4 # 595.27 x 841.89 points
    c = canvas.Canvas(pdf_filename, pagesize=A4)
    
    # Setup some colors and cases
    case_configs = [
        {"code": "ESL6A", "count": 10, "color": (37, 99, 235)},   # Blue
        {"code": "EST15A", "count": 5, "color": (220, 38, 38)},   # Red
        {"code": "ESL6B", "count": 35, "color": (16, 185, 129)}   # Green
    ]
    
    # Ensure a temp directory for images exists
    os.makedirs("temp_mock_imgs", exist_ok=True)
    
    current_y = 750.0
    item_index = 1
    
    def draw_header(c, title):
        c.setFont("Helvetica-Bold", 14)
        c.setFillColorRGB(37/255, 99/255, 235/255)
        c.drawString(50, 785, title)
        
        c.setFont("Helvetica", 8)
        c.setFillColorRGB(100/255, 100/255, 100/255)
        c.drawRightString(545, 785, "Relatorio de Fotos & Observacoes")
        
        c.setLineWidth(1)
        c.setStrokeColorRGB(37/255, 99/255, 235/255)
        c.line(50, 775, 545, 775)
    
    # Start on page 1
    draw_header(c, "Relatorio de Observacoes e Fotos")
    
    for case_cfg in case_configs:
        case_code = case_cfg["code"]
        count = case_cfg["count"]
        rgb_color = case_cfg["color"]
        
        for idx in range(1, count + 1):
            # Check if we need to wrap to a new page
            # Each item needs about 200 points of height
            if current_y < 220:
                c.showPage()
                current_y = 750.0
                draw_header(c, "Relatorio de Observacoes e Fotos")
            
            # Draw Item Metadata
            current_y -= 25
            c.setFont("Helvetica-Bold", 11)
            c.setFillColorRGB(37/255, 99/255, 235/255)
            c.drawString(50, current_y, f"CASE: {case_code}  |  ETIQUETA: ETQ-{item_index:03d}")
            
            current_y -= 15
            c.setFont("Helvetica-Bold", 9)
            c.setFillColorRGB(50/255, 50/255, 50/255)
            c.drawString(50, current_y, "Descricao: ")
            
            c.setFont("Helvetica", 9)
            c.setFillColorRGB(80/255, 80/255, 80/255)
            c.drawString(110, current_y, f"Item de teste para o case {case_code} numero {idx}")
            
            current_y -= 14
            status_str = "Recebido: Sim  |  Enviado: Nao  |  Ausente: Nao"
            c.setFont("Helvetica", 9)
            c.setFillColorRGB(100/255, 100/255, 100/255)
            c.drawString(50, current_y, status_str)
            
            # Observation
            current_y -= 14
            c.setFont("Helvetica-Bold", 9)
            c.setFillColorRGB(0, 150/255, 60/255)
            c.drawString(50, current_y, "Obs: ")
            
            c.setFont("Helvetica-Oblique", 9)
            c.setFillColorRGB(0, 150/255, 60/255)
            obs_text = f"Conferencia de {case_code} concluida OK - item {idx}"
            c.drawString(80, current_y, obs_text)
            
            # Image
            current_y -= 10
            img_path = f"temp_mock_imgs/img_{item_index:03d}.jpg"
            create_placeholder_image(img_path, f"{item_index:03d} ({case_code})", rgb_color)
            
            target_width = 180.0
            target_height = 120.0
            current_y -= target_height
            
            # Draw image centered
            img_x = 50 + (495 - target_width) / 2
            c.drawImage(img_path, img_x, current_y, width=target_width, height=target_height)
            
            # Separation line
            current_y -= 15
            c.setLineWidth(0.5)
            c.setStrokeColorRGB(220/255, 220/255, 220/255)
            c.line(50, current_y, 545, current_y)
            
            item_index += 1
            
    c.save()
    print("Mock PDF generated successfully!")

if __name__ == "__main__":
    generate_mock_pdf()

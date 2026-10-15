# SPDX-License-Identifier: GPL-3.0-only
"""Generate owned Office fixtures with images and formatting; never part of release assets."""
from pathlib import Path
from io import BytesIO
from PIL import Image, ImageDraw
from docx import Document
from docx.shared import Inches as WordInches, RGBColor as WordRGB
from pptx import Presentation
from pptx.util import Inches, Pt
from pptx.dml.color import RGBColor
from openpyxl import Workbook
from openpyxl.styles import PatternFill, Font, Alignment
from openpyxl.drawing.image import Image as SheetImage

out = Path(__file__).resolve().parents[1] / 'app/src/androidTest/assets/office'
out.mkdir(parents=True, exist_ok=True)
image = Image.new('RGB', (320, 180), '#197b63')
draw = ImageDraw.Draw(image)
draw.rectangle((30, 30, 130, 150), fill='#ffd84d')
draw.ellipse((180, 40, 280, 140), fill='#ffffff')
png = BytesIO(); image.save(png, format='PNG'); data = png.getvalue()

doc = Document()
doc.add_heading('OFFICE IMAGE TEST', 0)
r = doc.add_paragraph().add_run('Formatted Word document'); r.bold = True; r.font.color.rgb = WordRGB(25,123,99)
doc.add_picture(BytesIO(data), width=WordInches(3))
t = doc.add_table(rows=2, cols=2); t.style = 'Table Grid'
t.cell(0,0).text='Product'; t.cell(0,1).text='Total'; t.cell(1,0).text='Reader'; t.cell(1,1).text='42'
doc.sections[0].header.paragraphs[0].text='Header fixture'
doc.add_page_break(); doc.add_heading('SECOND PAGE', 1)
doc.save(out/'layout.docx')

pres = Presentation(); pres.slide_width = Inches(10); pres.slide_height = Inches(5.625)
for number in range(2):
 slide = pres.slides.add_slide(pres.slide_layouts[6]); slide.background.fill.solid(); slide.background.fill.fore_color.rgb = RGBColor(245,236,215)
 box = slide.shapes.add_textbox(Inches(.5), Inches(.4), Inches(8), Inches(.8)); run=box.text_frame.paragraphs[0].add_run(); run.text=f'SLIDE {number+1} IMAGE TEST'; run.font.size=Pt(30); run.font.bold=True; run.font.color.rgb=RGBColor(25,123,99)
 slide.shapes.add_picture(BytesIO(data), Inches(.6), Inches(1.6), width=Inches(4))
 table=slide.shapes.add_table(2,2, Inches(5), Inches(1.6), Inches(4), Inches(1.5)).table
 table.cell(0,0).text='Item'; table.cell(0,1).text='Total'; table.cell(1,0).text='Layout'; table.cell(1,1).text=str(42+number)
pres.save(out/'layout.pptx')

book=Workbook(); sheet=book.active; sheet.title='Summary'; sheet.merge_cells('A1:C1'); sheet['A1']='WORKBOOK IMAGE TEST'; sheet['A1'].font=Font(bold=True,size=20,color='197B63'); sheet['A1'].fill=PatternFill('solid',fgColor='FFD84D'); sheet['A1'].alignment=Alignment(horizontal='center'); sheet.row_dimensions[1].height=40
sheet['A3']='Product'; sheet['C3']='Amount'; sheet['A4']='Reader'; sheet['C4']=42; sheet['C4'].number_format='#,##0.00'
for c in ['A','B','C']:sheet.column_dimensions[c].width=22
sheet.add_image(SheetImage(BytesIO(data)),'A6'); book.create_sheet('Second sheet')['A1']='SECOND SHEET'
book.save(out/'layout.xlsx')
(out/'layout.rtf').write_text(r'{\rtf1\ansi\deff0 {\fonttbl{\f0 Arial;}}\f0\fs28\b RTF FORMAT TEST\b0\par Second paragraph.}')
print(out)

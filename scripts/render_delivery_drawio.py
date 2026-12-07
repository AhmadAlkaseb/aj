"""Editable Figure 6: a concrete reservation, publisher confirm and consumer ACK."""
from pathlib import Path
import xml.etree.ElementTree as E

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / 'documentation/report-figures'


def main():
    document = E.Element('mxfile', host='app.diagrams.net')
    diagram = E.SubElement(document, 'diagram', id='reliable-reservation', name='Figure 6 — Reliable reservation')
    model = E.SubElement(diagram, 'mxGraphModel', page='0', background='#ffffff')
    root = E.SubElement(model, 'root')
    E.SubElement(root, 'mxCell', id='0')
    E.SubElement(root, 'mxCell', id='1', parent='0')
    base = 'html=1;convertToSvg=1;whiteSpace=wrap;fontFamily=Arial;fontColor=#172b4d;fontSize=23;'

    def box(id, value, x, y, w, h, style='', parent='1'):
        cell = E.SubElement(root, 'mxCell', id=id, value=value,
                            style=base + style, vertex='1', parent=parent)
        E.SubElement(cell, 'mxGeometry', x=str(x), y=str(y), width=str(w), height=str(h), **{'as': 'geometry'})

    def text(id, value, x, y, w, h, size=23, color='#172b4d', parent='1'):
        box(id, value, x, y, w, h,
            f'text;strokeColor=none;fillColor=none;align=left;verticalAlign=middle;fontSize={size};fontColor={color};', parent)

    def lane(id, title, detail, x, w, fill, color):
        box(id, '', x, 178, w, 630,
            f'rounded=1;arcSize=5;container=1;pointerEvents=0;fillColor={fill};strokeColor=none;')
        text(id+'-title', title, 24, 16, w-48, 36, 27, color, id)
        text(id+'-detail', detail, 24, 57, w-48, 30, 20, '#475569', id)

    def card(id, title, detail, y, parent, w, color, height=102):
        box(id, f'<b>{title}</b><br>{detail}', 24, y, w-48, height,
            f'rounded=1;arcSize=8;fillColor=#ffffff;strokeColor={color};strokeWidth=1.5;align=left;verticalAlign=middle;spacing=16;', parent)

    def edge(id, source, target, label='', color='#2563a6', ports='', dashed=False):
        cell = E.SubElement(root, 'mxCell', id=id, source=source, target=target, value=label,
            edge='1', parent='1', style=base +
            f'edgeStyle=orthogonalEdgeStyle;rounded=1;orthogonalLoop=1;jettySize=auto;endArrow=block;endFill=1;strokeWidth=2;strokeColor={color};fontColor={color};fontSize=19;labelBackgroundColor=#ffffff;' +
            ('dashed=1;' if dashed else '') + ports)
        E.SubElement(cell, 'mxGeometry', relative='1', **{'as': 'geometry'})

    text('eyebrow', 'FIGURE 6  /  RELIABLE MESSAGE DELIVERY', 30, 10, 1380, 30, 19, '#64748b')
    text('title', '<b>How a car reservation reaches Orders</b>', 30, 50, 1380, 55, 39)
    text('example', 'Example: car C8 → order O17     |     quantityreserved event E42     |     Short IDs are illustrative',
         30, 115, 1380, 36, 23)
    lane('products', 'PRODUCTS', 'Owns the car reservation + outbox', 30, 420, '#edf5ff', '#2563a6')
    lane('rabbit', 'RABBITMQ', 'Holds messages until acknowledged', 510, 390, '#fff7e6', '#9c6720')
    lane('orders', 'ORDERS', 'Owns order status + inbox', 960, 450, '#edf8f3', '#187a69')

    card('save-reservation', '1  Reserve C8 for O17', 'ONE SQL transaction:<br>save reservation + outbox E42', 111, 'products', 420, '#2563a6')
    card('publish', '2  Publish stored event E42', 'quantityreserved → RabbitMQ<br>Keep outbox E42 until confirmed.', 257, 'products', 420, '#2563a6')
    card('queued', 'Persistent event E42', 'Ready = queued for Orders', 257, 'rabbit', 390, '#9c6720')
    card('delivered', '4  Receive event E42', 'Car C8 is reserved for O17.<br>Unacked = delivered, no ACK yet.', 257, 'orders', 450, '#187a69')
    card('confirmed', 'Broker confirms receipt', 'Publication accepted.<br>This is NOT an Orders ACK.', 407, 'rabbit', 390, '#9c6720')
    card('remove-outbox', '3  Remove outbox E42', 'Only after broker confirmation.<br>Products has finished sending.', 407, 'products', 420, '#2563a6')
    card('commit-order', '5  Commit order + inbox', 'ONE SQL transaction:<br>O17 = RESERVED + E42 processed', 407, 'orders', 450, '#187a69')
    card('ack', '6  Send consumer ACK', 'Only after the Orders commit.', 539, 'orders', 450, '#187a69', 72)
    card('removed', 'Remove the delivery', 'RabbitMQ delivery is complete.', 539, 'rabbit', 390, '#9c6720', 72)

    vertical = 'exitX=0.5;exitY=1;entryX=0.5;entryY=0;'
    right = 'exitX=1;exitY=0.5;entryX=0;entryY=0.5;'
    left = 'exitX=0;exitY=0.5;entryX=1;entryY=0.5;'
    edge('local-save-send', 'save-reservation', 'publish', ports=vertical)
    edge('publication', 'publish', 'queued', ports=right, dashed=True)
    edge('delivery', 'queued', 'delivered', ports=right, dashed=True)
    edge('publisher-confirm', 'queued', 'confirmed', color='#9c6720', ports=vertical)
    edge('outbox-cleanup', 'confirmed', 'remove-outbox', color='#9c6720', ports=left, dashed=True)
    edge('process', 'delivered', 'commit-order', color='#187a69', ports=vertical)
    edge('commit-before-ack', 'commit-order', 'ack', color='#187a69', ports=vertical)
    edge('consumer-ack', 'ack', 'removed', color='#187a69', ports=left, dashed=True)

    text('failure-title', '<b>If something fails, E42 keeps its identity.</b>', 30, 815, 1380, 40, 29)
    box('broker-outage', '<b>RabbitMQ unavailable?</b><br>E42 stays in the Products outbox.<br>The worker retries when the broker returns.',
        30, 880, 660, 120,
        'rounded=1;arcSize=8;fillColor=#f5f7fb;strokeColor=#d6deea;align=left;spacing=20;')
    box('crash-before-ack', '<b>Orders crashes after commit, before ACK?</b><br>RabbitMQ redelivers E42. The inbox already has E42:<br>skip the business update, then ACK.',
        720, 880, 690, 120,
        'rounded=1;arcSize=8;fillColor=#f5f7fb;strokeColor=#d6deea;align=left;spacing=20;')
    text('timing', 'Read within each lane from top to bottom. Broker confirmation and consumer processing may overlap.',
         30, 1030, 1380, 34, 20, '#475569')
    text('duplicate', 'A lost confirmation can also trigger a duplicate publish. The same eventId lets the Orders inbox recognise it.',
         30, 1068, 1380, 34, 20, '#475569')
    for id, y, dashed, label in [
        ('legend-message', 1146, True, 'Dashed: messages between services (event, broker confirmation or ACK).'),
        ('legend-local', 1194, False, 'Solid: processing steps within the same service.'),
    ]:
        cell = E.SubElement(root, 'mxCell', id=id, edge='1', parent='1',
            style='html=1;endArrow=block;endFill=1;strokeColor=#475569;strokeWidth=2;'
                  + ('dashed=1;' if dashed else ''))
        geometry = E.SubElement(cell, 'mxGeometry', relative='1', **{'as': 'geometry'})
        E.SubElement(geometry, 'mxPoint', x='30', y=str(y), **{'as': 'sourcePoint'})
        E.SubElement(geometry, 'mxPoint', x='160', y=str(y), **{'as': 'targetPoint'})
        text(id+'-label', label, 185, y-18, 1225, 36, 22, '#475569')
    E.indent(document)
    E.ElementTree(document).write(OUT/'message-delivery.drawio', encoding='utf-8', xml_declaration=True)


def export_formats():
    import os
    import subprocess
    from shutil import which
    binary = which('draw.io') or which('drawio') or 'C:/Program Files/draw.io/draw.io.exe'
    binary = str(Path(binary).resolve())
    env = os.environ.copy()
    env.pop('ELECTRON_RUN_AS_NODE', None)
    for extension in ['svg', 'pdf']:
        subprocess.run([binary, '-x', '-f', extension, '-e',
                        *(['--crop'] if extension == 'pdf' else []), '-o',
                        str(OUT / ('message-delivery.' + extension)),
                        str(OUT / 'message-delivery.drawio')],
                       env=env, check=True, timeout=60)


if __name__ == '__main__':
    import sys
    main()
    if '--export' in sys.argv:
        export_formats()

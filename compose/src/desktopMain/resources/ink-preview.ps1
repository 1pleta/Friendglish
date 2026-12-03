$ErrorActionPreference='Stop'
        Add-Type -AssemblyName PresentationCore,PresentationFramework
        $mem=[IO.MemoryStream]::new([Convert]::FromBase64String([Console]::ReadLine()))
        $strokes=[Windows.Ink.StrokeCollection]::new($mem)
        $v=[Windows.Media.DrawingVisual]::new()
        $d=$v.RenderOpen()
        $d.DrawRectangle([Windows.Media.Brushes]::White,$null,[Windows.Rect]::new(0,0,800,210))
        $strokes.Draw($d)
        $d.Close()
        $bmp=[Windows.Media.Imaging.RenderTargetBitmap]::new(800,210,96,96,[Windows.Media.PixelFormats]::Pbgra32)
        $bmp.Render($v)
        $e=[Windows.Media.Imaging.PngBitmapEncoder]::new()
        $e.Frames.Add([Windows.Media.Imaging.BitmapFrame]::Create($bmp))
        $o=[IO.MemoryStream]::new()
        $e.Save($o)
        [Console]::Write([Convert]::ToBase64String($o.ToArray()))


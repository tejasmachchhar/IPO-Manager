Attribute VB_Name = "IPOManager"
Option Explicit
'==========================================================================
' IPO Manager - Entry Form macros
' Import: Alt+F11 > File > Import File. Then run SetupWorkbook once (Alt+F8).
' Save the workbook as .xlsm afterwards.
' The Entry Form is data-driven: column H holds the exact column header of the
' target sheet, so Save/Update/Search/Delete write only to INPUT columns and never
' touch formulas. Deleted/overwritten values are written to the Audit Log sheet.
'==========================================================================
Private Const FRM As String = "Entry Form"
Private Const LASTROW As Long = 5000
Public TestMode As Boolean      'True only when testing without pop-ups
Public AutoYes As Boolean       'answer given to Yes/No questions in test mode
Public LastMsg As String

'------------------------------ helpers -----------------------------------
Private Sub Say(ByVal msg As String, Optional ByVal isErr As Boolean = False)
    LastMsg = IIf(isErr, "ERROR: ", "OK: ") & msg
    On Error Resume Next
    With Worksheets(FRM).Range("B3")
        .Value = Format(Now, "hh:mm") & "  " & msg
        .Font.Color = IIf(isErr, RGB(192, 0, 0), RGB(0, 128, 0))
    End With
    On Error GoTo 0
    If Not TestMode Then MsgBox msg, IIf(isErr, vbExclamation, vbInformation), "IPO Manager"
End Sub

Private Function Ask(ByVal msg As String) As Boolean
    If TestMode Then
        Ask = AutoYes
        If Not AutoYes Then LastMsg = "DECLINED: " & msg
    Else
        Ask = (MsgBox(msg, vbYesNo + vbQuestion, "IPO Manager") = vbYes)
    End If
End Function

Private Sub Unprot(ws As Worksheet)
    On Error Resume Next
    ws.Unprotect
    On Error GoTo 0
End Sub

Private Sub Prot(ws As Worksheet)
    On Error Resume Next
    ws.Protect AllowFiltering:=True, AllowFormattingColumns:=True
    On Error GoTo 0
End Sub

Private Function SecRow(ByVal key As String) As Long
    Dim r As Long, ws As Worksheet
    Set ws = Worksheets(FRM)
    For r = 1 To 400
        If CStr(ws.Cells(r, 10).Value) = key Then SecRow = r: Exit Function
    Next r
End Function

Private Function SecEnd(ByVal hr As Long) As Long
    Dim r As Long, ws As Worksheet
    Set ws = Worksheets(FRM)
    r = hr + 1
    Do While Len(CStr(ws.Cells(r, 8).Value)) > 0 And Len(CStr(ws.Cells(r, 10).Value)) = 0
        r = r + 1
    Loop
    SecEnd = r - 1
End Function

Private Function ColOf(ws As Worksheet, ByVal h As String) As Long
    Dim c As Long
    For c = 1 To 80
        If CStr(ws.Cells(3, c).Value) = h Then ColOf = c: Exit Function
    Next c
End Function

Private Function LastCol(ws As Worksheet) As Long
    LastCol = ws.Cells(3, ws.Columns.Count).End(xlToLeft).Column
End Function

Private Function LastUsed(ws As Worksheet) As Long
    LastUsed = ws.Cells(ws.Rows.Count, 1).End(xlUp).Row
    If LastUsed < 3 Then LastUsed = 3
End Function

Private Function FindRow(ws As Worksheet, ByVal id As String) As Long
    Dim r As Long, lr As Long
    If Len(id) = 0 Then Exit Function
    lr = LastUsed(ws)
    For r = 4 To lr
        If CStr(ws.Cells(r, 1).Value) = id Then FindRow = r: Exit Function
    Next r
End Function

Private Function Lk(ByVal sheetName As String, ByVal id As String, ByVal h As String) As Variant
    Dim ws As Worksheet, r As Long, c As Long
    Set ws = Worksheets(sheetName)
    r = FindRow(ws, id): c = ColOf(ws, h)
    If r > 0 And c > 0 Then Lk = ws.Cells(r, c).Value Else Lk = Empty
End Function

Private Function RefSheet(ByVal h As String) As String
    Select Case h
        Case "IPO ID": RefSheet = "IPO Master"
        Case "Account ID", "Sender Account ID", "Released To Account ID", "Received In Account ID", "Credited Account ID": RefSheet = "Account Master"
        Case "App ID": RefSheet = "Application Master"
        Case "Transfer ID": RefSheet = "Fund Transfer Ledger"
        Case "Sale ID": RefSheet = "Share Sale Ledger"
    End Select
End Function

Private Function DataSheets() As Variant
    DataSheets = Array("IPO Master", "Account Master", "Application Master", "Fund Transfer Ledger", "Fund Allocation Ledger", _
        "Refund Ledger", "Return Ledger", "Allotment Master", "Share Sale Ledger", "Bank Credit Ledger")
End Function

Private Function CleanVal(ByVal v As Variant, ByVal h As String) As Variant
    Dim s As String
    If IsEmpty(v) Then CleanVal = "": Exit Function
    If VarType(v) = vbString Then
        s = Trim(v)
        If Right(h, 2) = "ID" And InStr(s, " | ") > 0 Then s = Left(s, InStr(s, " | ") - 1)
        CleanVal = s
    Else
        CleanVal = v
    End If
End Function

Private Function GV(heads() As String, vals() As Variant, ByVal n As Long, ByVal h As String) As Variant
    Dim i As Long
    For i = 1 To n
        If heads(i) = h Then GV = vals(i): Exit Function
    Next i
    GV = ""
End Function

Private Function NewID(ByVal prefix As String, ws As Worksheet) As String
    Dim st As Worksheet, r As Long, n As Long, m As Long, lr As Long, s As String
    Set st = Worksheets("Settings")
    For r = 4 To 40
        If CStr(st.Cells(r, 10).Value) = prefix Then Exit For
    Next r
    n = 0
    If r <= 40 Then n = Val(st.Cells(r, 11).Value)
    lr = LastUsed(ws)
    Dim i As Long
    For i = 4 To lr
        s = CStr(ws.Cells(i, 1).Value)
        If Left(s, Len(prefix)) = prefix Then
            m = Val(Mid(s, Len(prefix) + 1))
            If m > n Then n = m
        End If
    Next i
    n = n + 1
    If r <= 40 Then st.Cells(r, 11).Value = n
    NewID = prefix & Format(n, "0000")
End Function

Private Sub LogIt(ByVal act As String, ByVal sh As String, ByVal id As String, ByVal det As String)
    Dim ws As Worksheet, r As Long
    Set ws = Worksheets("Audit Log")
    r = ws.Cells(ws.Rows.Count, 1).End(xlUp).Row + 1
    If r < 4 Then r = 4
    ws.Cells(r, 1).Value = Format(Now, "yyyy-mm-dd hh:nn:ss")
    ws.Cells(r, 2).Value = act
    ws.Cells(r, 3).Value = sh
    ws.Cells(r, 4).Value = id
    ws.Cells(r, 5).Value = det
End Sub

Private Function RowDetails(ws As Worksheet, ByVal r As Long) As String
    Dim c As Long, s As String
    For c = 1 To LastCol(ws)
        If Not ws.Cells(r, c).HasFormula Then
            If Len(CStr(ws.Cells(r, c).Value)) > 0 Then s = s & ws.Cells(3, c).Value & "=" & CStr(ws.Cells(r, c).Value) & "; "
        End If
    Next c
    RowDetails = s
End Function

'Next empty input row; builds new formula rows when the pre-built capacity is used up
Private Function NextRow(ws As Worksheet) As Long
    Dim r As Long, c As Long, lc As Long, empt As Boolean
    lc = LastCol(ws)
    For r = 4 To LASTROW
        empt = True
        For c = 1 To lc
            If Not ws.Cells(r, c).HasFormula Then
                If Len(CStr(ws.Cells(r, c).Value)) > 0 Then empt = False: Exit For
            End If
        Next c
        If empt Then
            If Not RowHasFormulas(ws, r, lc) Then ExtendRow ws, r, lc
            NextRow = r: Exit Function
        End If
    Next r
End Function

Private Function RowHasFormulas(ws As Worksheet, ByVal r As Long, ByVal lc As Long) As Boolean
    Dim c As Long
    For c = 1 To lc
        If ws.Cells(r - 1, c).HasFormula Then
            RowHasFormulas = ws.Cells(r, c).HasFormula
            Exit Function
        End If
    Next c
    RowHasFormulas = True
End Function

Private Sub ExtendRow(ws As Worksheet, ByVal r As Long, ByVal lc As Long)
    Dim c As Long
    ws.Range(ws.Cells(r - 1, 1), ws.Cells(r - 1, lc)).Copy ws.Range(ws.Cells(r, 1), ws.Cells(r, lc))
    For c = 1 To lc
        If Not ws.Cells(r - 1, c).HasFormula Then ws.Cells(r, c).ClearContents
    Next c
    On Error Resume Next
    If ws.ListObjects.Count > 0 Then ws.ListObjects(1).Resize ws.Range(ws.Cells(3, 1), ws.Cells(r, lc))
    Application.CutCopyMode = False
    On Error GoTo 0
End Sub

Private Function GenericDup(ws As Worksheet, heads() As String, vals() As Variant, ByVal n As Long, ByVal skipRow As Long) As Boolean
    Dim r As Long, i As Long, ok As Boolean, c As Long, any1 As Boolean
    For r = 4 To LastUsed(ws)
        If r <> skipRow And Len(CStr(ws.Cells(r, 1).Value)) > 0 Then
            ok = True: any1 = False
            For i = 2 To n
                If Len(CStr(vals(i))) > 0 Then
                    any1 = True
                    c = ColOf(ws, heads(i))
                    If CStr(ws.Cells(r, c).Value) <> CStr(vals(i)) Then ok = False: Exit For
                End If
            Next i
            If ok And any1 Then GenericDup = True: Exit Function
        End If
    Next r
End Function

Private Function ColHas(ws As Worksheet, ByVal h As String, ByVal v As String, ByVal skipRow As Long) As Boolean
    Dim r As Long, c As Long
    If Len(v) = 0 Then Exit Function
    c = ColOf(ws, h)
    For r = 4 To LastUsed(ws)
        If r <> skipRow Then
            If CStr(ws.Cells(r, c).Value) = v Then ColHas = True: Exit Function
        End If
    Next r
End Function

'--------------------------- business rules --------------------------------
'Returns "" when fine; "BLOCK:text" to refuse; "ASK:text" for a Yes/No confirmation
Private Function Rules(ByVal key As String, heads() As String, vals() As Variant, ByVal n As Long, ws As Worksheet, ByVal skipRow As Long) As String
    Dim x As Variant, free As Double, amt As Double
    Dim s As String
    Application.Calculate
    free = Val(Worksheets("Fund Reconciliation").Range("B13").Value)
    Select Case key
    Case "ipo"
        If ColHas(ws, "IPO Name", CStr(GV(heads, vals, n, "IPO Name")), skipRow) Then Rules = "BLOCK:An IPO with this name already exists.": Exit Function
        If IsDate(GV(heads, vals, n, "Opening Date")) And IsDate(GV(heads, vals, n, "Closing Date")) Then
            If CDate(GV(heads, vals, n, "Closing Date")) < CDate(GV(heads, vals, n, "Opening Date")) Then Rules = "BLOCK:Closing date is before opening date.": Exit Function
        End If
        If Val(GV(heads, vals, n, "Lot Size")) <= 0 Then Rules = "BLOCK:Lot size must be above 0.": Exit Function
        If Len(CStr(GV(heads, vals, n, "Price Min"))) > 0 Then
            If Val(GV(heads, vals, n, "Price Min")) > Val(GV(heads, vals, n, "Price Max")) Then Rules = "BLOCK:Price Min is above Price Max.": Exit Function
        End If
    Case "acc"
        If ColHas(ws, "Account Nickname", CStr(GV(heads, vals, n, "Account Nickname")), skipRow) Then Rules = "BLOCK:An account with this nickname already exists.": Exit Function
    Case "app"
        If Val(GV(heads, vals, n, "Number of Lots")) <= 0 Then Rules = "BLOCK:Number of lots must be above 0.": Exit Function
        If ColHas(ws, "Application Number", CStr(GV(heads, vals, n, "Application Number")), skipRow) Then Rules = "BLOCK:Duplicate application number.": Exit Function
        x = Lk("Account Master", CStr(GV(heads, vals, n, "Account ID")), "Owner Type")
        If (x = "Friend" And GV(heads, vals, n, "Application Method") = "Self") Or (x = "Self" And GV(heads, vals, n, "Application Method") = "Friend") Then _
            Rules = "ASK:The method does not match the account owner type. Continue?"
        If Len(Rules) = 0 Then
            Dim r2 As Long, lc As Long
            For r2 = 4 To LastUsed(ws)
                If r2 <> skipRow Then
                    If CStr(ws.Cells(r2, 2).Value) = CStr(GV(heads, vals, n, "IPO ID")) And CStr(ws.Cells(r2, 4).Value) = CStr(GV(heads, vals, n, "Account ID")) And CStr(ws.Cells(r2, ColOf(ws, "Application Stage")).Value) <> "Rejected" Then
                        Rules = "ASK:This account already has an application for this IPO. Add another anyway?": Exit For
                    End If
                End If
            Next r2
        End If
        If Len(Rules) = 0 Then
            x = Lk("IPO Master", CStr(GV(heads, vals, n, "IPO ID")), "Closing Date")
            If IsDate(x) And IsDate(GV(heads, vals, n, "Application Date")) Then
                If CDate(GV(heads, vals, n, "Application Date")) > CDate(x) Then Rules = "ASK:Application date is after the IPO closing date. Continue?"
            End If
        End If
    Case "trf"
        If Val(GV(heads, vals, n, "Transfer Amount")) <= 0 Then Rules = "BLOCK:Transfer amount must be above 0.": Exit Function
        If ColHas(ws, "UTR / Reference", CStr(GV(heads, vals, n, "UTR / Reference")), skipRow) Then Rules = "BLOCK:Duplicate UTR / reference.": Exit Function
    Case "alc"
        amt = Val(GV(heads, vals, n, "Amount Used"))
        If amt <= 0 Then Rules = "BLOCK:Amount must be above 0.": Exit Function
        If Lk("Application Master", CStr(GV(heads, vals, n, "App ID")), "Application Method") <> "Friend" Then Rules = "BLOCK:Fund utilization is only for applications made through the friend.": Exit Function
        x = Val(Lk("Application Master", CStr(GV(heads, vals, n, "App ID")), "Application Amount")) - Val(Lk("Application Master", CStr(GV(heads, vals, n, "App ID")), "Friend Funds Linked"))
        If amt > x + 0.005 Then Rules = "ASK:Amount exceeds what this application still needs (" & Format(x, "#,##0.00") & "). Continue?": Exit Function
        If amt > free + 0.005 Then Rules = "ASK:Amount exceeds the free balance with friend (" & Format(free, "#,##0.00") & "). Continue?": Exit Function
        If Len(CStr(GV(heads, vals, n, "Transfer ID"))) > 0 Then
            x = Val(Lk("Fund Transfer Ledger", CStr(GV(heads, vals, n, "Transfer ID")), "Unused From Transfer"))
            If amt > x + 0.005 Then Rules = "ASK:Amount exceeds the unused part of that transfer (" & Format(x, "#,##0.00") & "). Continue?"
        End If
    Case "rfd"
        amt = Val(GV(heads, vals, n, "Amount Released"))
        If amt <= 0 Then Rules = "BLOCK:Amount must be above 0.": Exit Function
        x = Val(Lk("Application Master", CStr(GV(heads, vals, n, "App ID")), "Outstanding"))
        If amt > x + 0.005 Then Rules = "ASK:Refund is more than the outstanding blocked amount (" & Format(x, "#,##0.00") & "). Continue?"
    Case "ret"
        amt = Val(GV(heads, vals, n, "Return Amount"))
        If amt <= 0 Then Rules = "BLOCK:Amount must be above 0.": Exit Function
        If GV(heads, vals, n, "Return Status") = "Received" Then
            If Not IsDate(GV(heads, vals, n, "Received Date")) Then Rules = "BLOCK:Enter the received date for a Received return.": Exit Function
            If amt > free + 0.005 Then Rules = "ASK:Return is more than the free balance (" & Format(free, "#,##0.00") & "). Continue?"
        End If
        If ColHas(ws, "UTR / Reference", CStr(GV(heads, vals, n, "UTR / Reference")), skipRow) Then Rules = "BLOCK:Duplicate UTR / reference."
    Case "alt"
        If ColHas(ws, "App ID", CStr(GV(heads, vals, n, "App ID")), skipRow) Then Rules = "BLOCK:This application already has an allotment record. Search and Update it.": Exit Function
        If GV(heads, vals, n, "Result") = "Allotted" Then
            amt = Val(GV(heads, vals, n, "Shares Allotted"))
            If amt <= 0 Then Rules = "BLOCK:Enter shares allotted.": Exit Function
            If amt > Val(Lk("Application Master", CStr(GV(heads, vals, n, "App ID")), "Shares Applied")) Then Rules = "BLOCK:Shares allotted exceed shares applied.": Exit Function
        ElseIf Val(GV(heads, vals, n, "Shares Allotted")) > 0 Then
            Rules = "BLOCK:Not Allotted cannot have shares.": Exit Function
        End If
    Case "sal"
        If Lk("Application Master", CStr(GV(heads, vals, n, "App ID")), "Allotment Result") <> "Allotted" Then Rules = "BLOCK:This application is not recorded as Allotted.": Exit Function
        x = Val(Lk("Application Master", CStr(GV(heads, vals, n, "App ID")), "Shares Held"))
        If skipRow > 0 Then x = x + Val(ws.Cells(skipRow, ColOf(ws, "Shares Sold")).Value)
        If Val(GV(heads, vals, n, "Shares Sold")) > x Then Rules = "BLOCK:You are selling more shares than held (" & x & ").": Exit Function
        If Val(GV(heads, vals, n, "Shares Sold")) <= 0 Then Rules = "BLOCK:Shares sold must be above 0."
    Case "crd"
        If ColHas(ws, "UTR / Reference", CStr(GV(heads, vals, n, "UTR / Reference")), skipRow) Then Rules = "BLOCK:Duplicate UTR / reference.": Exit Function
        x = Val(Lk("Share Sale Ledger", CStr(GV(heads, vals, n, "Sale ID")), "Credit Pending"))
        If skipRow > 0 Then x = x + Val(ws.Cells(skipRow, ColOf(ws, "Amount Credited")).Value)
        If Val(GV(heads, vals, n, "Amount Credited")) > x + 0.005 Then Rules = "ASK:Credit is more than the pending sale amount (" & Format(x, "#,##0.00") & "). Continue?"
    End Select
End Function

'--------------------------- form read / write ------------------------------
Private Function ReadForm(ByVal hr As Long, heads() As String, vals() As Variant, ByRef n As Long, ByRef msg As String) As Boolean
    Dim f As Worksheet, r As Long, er As Long, i As Long, v As Variant, t As String, h As String
    Set f = Worksheets(FRM)
    er = SecEnd(hr): n = er - hr
    ReDim heads(1 To n): ReDim vals(1 To n)
    For r = hr + 1 To er
        i = r - hr
        h = CStr(f.Cells(r, 8).Value): heads(i) = h
        v = CleanVal(f.Cells(r, 2).Value, h)
        t = CStr(f.Cells(r, 6).Value)
        If Len(CStr(v)) > 0 Then
            Select Case t
            Case "d": If IsDate(v) Then v = CDate(v) Else msg = h & " is not a valid date.": Exit Function
            Case "n": If IsNumeric(v) Then v = CDbl(v) Else msg = h & " must be a number.": Exit Function
                      If v < 0 Then msg = h & " cannot be negative.": Exit Function
            Case "h": If IsDate(v) Then v = CDate(v) Else msg = h & " is not a valid time.": Exit Function
            End Select
        End If
        vals(i) = v
        If f.Cells(r, 7).Value = "Y" And Len(CStr(v)) = 0 Then msg = h & " is required.": Exit Function
    Next r
    'references must exist
    For i = 2 To n
        If Len(RefSheet(heads(i))) > 0 And Len(CStr(vals(i))) > 0 Then
            If FindRow(Worksheets(RefSheet(heads(i))), CStr(vals(i))) = 0 Then msg = heads(i) & " '" & vals(i) & "' does not exist.": Exit Function
        End If
    Next i
    ReadForm = True
End Function

Private Sub WriteRow(ws As Worksheet, ByVal r As Long, heads() As String, vals() As Variant, ByVal n As Long)
    Dim i As Long, c As Long
    For i = 1 To n
        c = ColOf(ws, heads(i))
        If c > 0 Then
            If Not ws.Cells(r, c).HasFormula Then
                If Len(CStr(vals(i))) = 0 Then
                    ws.Cells(r, c).ClearContents
                Else
                    ws.Cells(r, c).Value = vals(i)
                End If
            End If
        End If
    Next i
End Sub

'------------------------------ public actions ------------------------------
Public Sub DoSave(ByVal key As String)
    Dim hr As Long, n As Long, msg As String, heads() As String, vals() As Variant
    Dim ws As Worksheet, r As Long, rl As String, id As String
    On Error GoTo EH
    hr = SecRow(key)
    If hr = 0 Then Say "Unknown form " & key, True: Exit Sub
    Set ws = Worksheets(CStr(Worksheets(FRM).Cells(hr, 8).Value))
    If Not ReadForm(hr, heads, vals, n, msg) Then Say msg, True: Exit Sub
    If Len(CStr(vals(1))) > 0 Then Say "An ID is already filled in. Use Update to change that record, or press Clear for a new one.", True: Exit Sub
    rl = Rules(key, heads, vals, n, ws, 0)
    If Left(rl, 6) = "BLOCK:" Then Say Mid(rl, 7), True: Exit Sub
    If Left(rl, 4) = "ASK:" Then If Not Ask(Mid(rl, 5)) Then Say "Not saved.", True: Exit Sub
    If GenericDup(ws, heads, vals, n, 0) Then If Not Ask("An identical record already exists. Save a duplicate?") Then Say "Not saved (duplicate).", True: Exit Sub
    Unprot ws
    r = NextRow(ws)
    If r = 0 Then Prot ws: Say "No free row found.", True: Exit Sub
    id = NewID(CStr(Worksheets(FRM).Cells(hr, 9).Value), ws)
    vals(1) = id
    WriteRow ws, r, heads, vals, n
    Prot ws
    LogIt "SAVE", ws.Name, id, RowDetails(ws, r)
    Worksheets(FRM).Cells(hr + 1, 2).Value = id
    Say "Saved " & id & " in " & ws.Name & ".", False
    Exit Sub
EH:
    On Error Resume Next
    Prot ws
    Say "Save failed: " & Err.Description, True
End Sub

Public Sub DoUpdate(ByVal key As String)
    Dim hr As Long, n As Long, msg As String, heads() As String, vals() As Variant
    Dim ws As Worksheet, r As Long, rl As String, old As String
    On Error GoTo EH
    hr = SecRow(key)
    Set ws = Worksheets(CStr(Worksheets(FRM).Cells(hr, 8).Value))
    If Not ReadForm(hr, heads, vals, n, msg) Then Say msg, True: Exit Sub
    r = FindRow(ws, CStr(vals(1)))
    If r = 0 Then Say "Pick or type an existing ID, then press Search first.", True: Exit Sub
    rl = Rules(key, heads, vals, n, ws, r)
    If Left(rl, 6) = "BLOCK:" Then Say Mid(rl, 7), True: Exit Sub
    If Left(rl, 4) = "ASK:" Then If Not Ask(Mid(rl, 5)) Then Say "Not updated.", True: Exit Sub
    old = RowDetails(ws, r)
    Unprot ws
    WriteRow ws, r, heads, vals, n
    Prot ws
    LogIt "UPDATE", ws.Name, CStr(vals(1)), "BEFORE: " & old
    Say "Updated " & vals(1) & ".", False
    Exit Sub
EH:
    On Error Resume Next
    Prot ws
    Say "Update failed: " & Err.Description, True
End Sub

Public Sub DoSearch(ByVal key As String)
    Dim hr As Long, er As Long, f As Worksheet, ws As Worksheet, r As Long, rr As Long, c As Long, id As String, q As String
    On Error GoTo EH
    Set f = Worksheets(FRM)
    hr = SecRow(key): er = SecEnd(hr)
    Set ws = Worksheets(CStr(f.Cells(hr, 8).Value))
    q = CStr(CleanVal(f.Cells(hr + 1, 2).Value, "ID"))
    If Len(q) = 0 Then Say "Type or pick an ID (or an IPO name) in the first field.", True: Exit Sub
    r = FindRow(ws, q)
    If r = 0 And key = "ipo" Then
        For rr = 4 To LastUsed(ws)
            If LCase(CStr(ws.Cells(rr, 2).Value)) = LCase(q) Then r = rr: Exit For
        Next rr
    End If
    If r = 0 And key = "acc" Then
        For rr = 4 To LastUsed(ws)
            If LCase(CStr(ws.Cells(rr, ColOf(ws, "Account Nickname")).Value)) = LCase(q) Then r = rr: Exit For
        Next rr
    End If
    If r = 0 Then Say "No record found for '" & q & "'.", True: Exit Sub
    For rr = hr + 1 To er
        c = ColOf(ws, CStr(f.Cells(rr, 8).Value))
        If c > 0 Then f.Cells(rr, 2).Value = ws.Cells(r, c).Value
    Next rr
    Say "Loaded " & ws.Cells(r, 1).Value & ". Edit the fields and press Update.", False
    Exit Sub
EH:
    Say "Search failed: " & Err.Description, True
End Sub

Public Sub DoDelete(ByVal key As String)
    Dim hr As Long, f As Worksheet, ws As Worksheet, w2 As Worksheet, r As Long, id As String
    Dim v As Variant, c As Long, i As Long, k As Long, lc As Long, used As String, old As String
    On Error GoTo EH
    Set f = Worksheets(FRM)
    hr = SecRow(key)
    Set ws = Worksheets(CStr(f.Cells(hr, 8).Value))
    id = CStr(CleanVal(f.Cells(hr + 1, 2).Value, "ID"))
    r = FindRow(ws, id)
    If r = 0 Then Say "Pick an existing ID to delete.", True: Exit Sub
    For Each v In DataSheets()
        If CStr(v) <> ws.Name Then
            Set w2 = Worksheets(CStr(v))
            lc = LastCol(w2)
            For c = 2 To lc
                If Right(CStr(w2.Cells(3, c).Value), 2) = "ID" And Not w2.Cells(4, c).HasFormula Then
                    For k = 4 To LastUsed(w2)
                        If CStr(w2.Cells(k, c).Value) = id Then used = used & w2.Name & " row " & k & "; ": Exit For
                    Next k
                End If
            Next c
        End If
    Next v
    If Len(used) > 0 Then Say id & " is used by other records and cannot be deleted: " & used, True: Exit Sub
    If Not Ask("Delete " & id & " from " & ws.Name & "? The old values will be kept in the Audit Log.") Then Say "Delete cancelled.", True: Exit Sub
    old = RowDetails(ws, r)
    Unprot ws
    lc = LastCol(ws)
    For c = 1 To lc
        If Not ws.Cells(r, c).HasFormula Then ws.Cells(r, c).ClearContents
    Next c
    Prot ws
    LogIt "DELETE", ws.Name, id, old
    DoClear key
    Say "Deleted " & id & " (kept in Audit Log).", False
    Exit Sub
EH:
    On Error Resume Next
    Prot ws
    Say "Delete failed: " & Err.Description, True
End Sub

Public Sub DoClear(ByVal key As String)
    Dim hr As Long, er As Long, r As Long
    hr = SecRow(key): er = SecEnd(hr)
    For r = hr + 1 To er
        Worksheets(FRM).Cells(r, 2).ClearContents
    Next r
End Sub

'------------------------------ buttons -------------------------------------
Public Sub BtnClick()
    Dim p() As String
    p = Split(CStr(Application.Caller), "_")
    Select Case p(0)
        Case "save": DoSave p(1)
        Case "update": DoUpdate p(1)
        Case "search": DoSearch p(1)
        Case "delete": DoDelete p(1)
        Case "clear": DoClear p(1)
    End Select
End Sub

Public Sub SetupWorkbook()
    Dim f As Worksheet, r As Long, b As Object, names As Variant, caps As Variant, i As Long, x As Double
    Set f = Worksheets(FRM)
    Unprot f
    On Error Resume Next
    f.Buttons.Delete
    On Error GoTo 0
    names = Array("save", "update", "search", "delete", "clear")
    caps = Array("Save", "Update", "Search", "Delete", "Clear")
    For r = 1 To 400
        If Len(CStr(f.Cells(r, 10).Value)) > 0 Then
            x = f.Cells(r, 3).Left + 4
            For i = 0 To 4
                Set b = f.Buttons.Add(x, f.Cells(r, 3).Top + 3, 66, f.Cells(r, 3).Height - 6)
                b.Name = names(i) & "_" & f.Cells(r, 10).Value
                b.Caption = caps(i)
                b.OnAction = "BtnClick"
                x = x + 70
            Next i
        End If
    Next r
    Prot f
    Dim d As Worksheet
    Set d = Worksheets("Dashboard")
    Unprot d
    On Error Resume Next
    d.Buttons.Delete
    On Error GoTo 0
    d.Rows(6).RowHeight = 24
    Set b = d.Buttons.Add(d.Range("A6").Left + 4, d.Range("A6").Top + 2, 120, 20)
    b.Caption = "Backup copy": b.OnAction = "BackupWorkbook"
    Set b = d.Buttons.Add(d.Range("B6").Left + 4, d.Range("B6").Top + 2, 120, 20)
    b.Caption = "Export PDF": b.OnAction = "ExportDashboardPDF"
    Prot d
    MsgBox "Buttons added. Now save the file as an Excel Macro-Enabled Workbook (.xlsm).", vbInformation, "IPO Manager"
End Sub

Public Sub BackupWorkbook()
    Dim p As String, fn As String
    On Error GoTo EH
    p = ThisWorkbook.Path
    If Len(p) = 0 Then MsgBox "Save the workbook first.", vbExclamation: Exit Sub
    fn = p & Application.PathSeparator & "Backup_" & Format(Now, "yyyymmdd_hhnnss") & "_" & ThisWorkbook.Name
    ThisWorkbook.SaveCopyAs fn
    MsgBox "Backup saved: " & fn, vbInformation, "IPO Manager"
    Exit Sub
EH:
    MsgBox "Backup failed: " & Err.Description, vbExclamation
End Sub

Public Sub ExportDashboardPDF()
    Dim fn As String
    On Error GoTo EH
    If Len(ThisWorkbook.Path) = 0 Then MsgBox "Save the workbook first.", vbExclamation: Exit Sub
    fn = ThisWorkbook.Path & Application.PathSeparator & "Dashboard_" & Format(Now, "yyyymmdd_hhnnss") & ".pdf"
    Worksheets("Dashboard").ExportAsFixedFormat Type:=xlTypePDF, Filename:=fn
    MsgBox "PDF saved: " & fn, vbInformation, "IPO Manager"
    Exit Sub
EH:
    MsgBox "PDF export failed: " & Err.Description, vbExclamation
End Sub

'Use on any report sheet: select the sheet, run this macro
Public Sub ExportActiveSheetPDF()
    Dim fn As String
    On Error GoTo EH
    fn = ThisWorkbook.Path & Application.PathSeparator & Replace(ActiveSheet.Name, " ", "_") & "_" & Format(Now, "yyyymmdd_hhnnss") & ".pdf"
    ActiveSheet.ExportAsFixedFormat Type:=xlTypePDF, Filename:=fn
    MsgBox "PDF saved: " & fn, vbInformation, "IPO Manager"
    Exit Sub
EH:
    MsgBox "PDF export failed: " & Err.Description, vbExclamation
End Sub

'Used only for automated testing (suppresses pop-ups). Leave alone.
Public Sub SetTestMode(ByVal t As Boolean, ByVal yes As Boolean)
    TestMode = t: AutoYes = yes
End Sub
